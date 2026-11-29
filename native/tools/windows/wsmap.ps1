param([int]$ProcessId, [int]$Top = 14)
# Private working set (Task Manager "Memory") page by page: every resident page that is not shared is
# attributed to the region it belongs to (an image module, a mapped file, or a private allocation).
if (-not ('Ws.Q' -as [type])) {
Add-Type -TypeDefinition @'
using System; using System.Collections.Generic; using System.Runtime.InteropServices; using System.Text;
namespace Ws {
  [StructLayout(LayoutKind.Sequential)] public struct MBI { public IntPtr BaseAddress, AllocationBase; public uint AllocationProtect; public ushort PartitionId; public IntPtr RegionSize; public uint State, Protect, Type; }
  public static class Q {
    [DllImport("kernel32")] static extern IntPtr OpenProcess(uint a, bool i, int pid);
    [DllImport("kernel32")] static extern IntPtr VirtualQueryEx(IntPtr h, IntPtr a, out MBI m, IntPtr l);
    [DllImport("psapi")] static extern bool QueryWorkingSet(IntPtr h, IntPtr buf, int size);
    [DllImport("psapi", CharSet=CharSet.Unicode)] static extern uint GetMappedFileNameW(IntPtr h, IntPtr a, StringBuilder s, uint n);
    public static Dictionary<string,long> Run(int pid) {
      var h = OpenProcess(0x0410 | 0x0400, false, pid);
      // Regions, sorted by address.
      var starts = new List<long>(); var ends = new List<long>(); var labels = new List<string>();
      long a = 0; MBI m; var allocLabel = new Dictionary<long,string>();
      while (VirtualQueryEx(h, (IntPtr)a, out m, (IntPtr)Marshal.SizeOf(typeof(MBI))) != IntPtr.Zero) {
        long size = (long)m.RegionSize; if (size <= 0) break;
        if (m.State == 0x1000) {
          string label;
          if (m.Type == 0x20000) {
            long ab = (long)m.AllocationBase;
            label = ((m.Protect & 0x400) != 0) ? "private: GPU write-combined" : "private alloc @0x" + ab.ToString("X");
          } else {
            var sb = new StringBuilder(512); string name = GetMappedFileNameW(h, m.BaseAddress, sb, 512) > 0 ? System.IO.Path.GetFileName(sb.ToString()) : "?";
            label = (m.Type == 0x1000000 ? "image: " : "mapped: ") + name;
          }
          starts.Add((long)m.BaseAddress); ends.Add((long)m.BaseAddress + size); labels.Add(label);
        }
        a = (long)m.BaseAddress + size;
      }
      // Working set entries: 8 bytes each after an 8-byte count.
      int cap = 1 << 22; IntPtr buf = Marshal.AllocHGlobal(8 + cap * 8);
      var result = new Dictionary<string,long>();
      try {
        if (!QueryWorkingSet(h, buf, 8 + cap * 8)) throw new Exception("QueryWorkingSet " + Marshal.GetLastWin32Error());
        long n = Marshal.ReadInt64(buf);
        for (long i = 0; i < n; i++) {
          long e = Marshal.ReadInt64(buf, (int)(8 + i * 8));
          bool shared = ((e >> 8) & 1) != 0; if (shared) continue;
          long page = e & ~0xFFFL;
          int idx = starts.BinarySearch(page); if (idx < 0) idx = ~idx - 1;
          string label = (idx >= 0 && page < ends[idx]) ? labels[idx] : "unknown";
          long v; result.TryGetValue(label, out v); result[label] = v + 4096;
        }
      } finally { Marshal.FreeHGlobal(buf); }
      return result;
    }
  }
}
'@
}
$d = [Ws.Q]::Run($ProcessId)
$total = ($d.Values | Measure-Object -Sum).Sum
"private working set: {0:N1} MB" -f ($total / 1MB)
# Small private allocations are grouped together; large ones are listed by address.
$rows = foreach ($k in $d.Keys) { [pscustomobject]@{ MB = [math]::Round($d[$k] / 1MB, 1); Owner = $k } }
$small = $rows | Where-Object { $_.Owner -like 'private alloc*' -and $_.MB -lt 2 }
$rows = @($rows | Where-Object { -not ($_.Owner -like 'private alloc*' -and $_.MB -lt 2) }) + [pscustomobject]@{ MB = [math]::Round(($small | Measure-Object MB -Sum).Sum, 1); Owner = "private allocs < 2 MB each ($($small.Count))" }
$rows | Sort-Object MB -Descending | Select-Object -First $Top | Format-Table -AutoSize | Out-String -Width 200
