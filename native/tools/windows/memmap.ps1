param([int]$ProcessId, [int]$Top = 15)
# Committed memory of a process by kind: image sections (per module, private = written copy-on-write),
# mapped files, private regions (with write-combined GPU memory separated), largest private regions.
if (-not ('Mem.Q' -as [type])) {
Add-Type -TypeDefinition @'
using System; using System.Collections.Generic; using System.Runtime.InteropServices; using System.Text;
namespace Mem {
  [StructLayout(LayoutKind.Sequential)] public struct MBI { public IntPtr BaseAddress, AllocationBase; public uint AllocationProtect; public ushort PartitionId; public IntPtr RegionSize; public uint State, Protect, Type; }
  public class Region { public long Base, AllocBase, Size; public uint Protect, Type; public string Module; }
  public static class Q {
    [DllImport("kernel32")] static extern IntPtr OpenProcess(uint a, bool i, int pid);
    [DllImport("kernel32")] static extern IntPtr VirtualQueryEx(IntPtr h, IntPtr a, out MBI m, IntPtr l);
    [DllImport("psapi", CharSet=CharSet.Unicode)] static extern uint GetMappedFileNameW(IntPtr h, IntPtr a, StringBuilder s, uint n);
    public static List<Region> Walk(int pid) {
      var h = OpenProcess(0x0410, false, pid); var list = new List<Region>(); long a = 0; MBI m;
      while (VirtualQueryEx(h, (IntPtr)a, out m, (IntPtr)Marshal.SizeOf(typeof(MBI))) != IntPtr.Zero) {
        long size = (long)m.RegionSize;
        if (m.State == 0x1000) {
          var r = new Region { Base = (long)m.BaseAddress, AllocBase = (long)m.AllocationBase, Size = size, Protect = m.Protect, Type = m.Type };
          if (m.Type != 0x20000) { var sb = new StringBuilder(512); if (GetMappedFileNameW(h, m.BaseAddress, sb, 512) > 0) r.Module = System.IO.Path.GetFileName(sb.ToString()); }
          list.Add(r);
        }
        a = (long)m.BaseAddress + size; if (size <= 0) break;
      }
      return list;
    }
  }
}
'@
}
$r = [Mem.Q]::Walk($ProcessId)
$mb = { param($x) [math]::Round($x / 1MB, 1) }
$image = $r | Where-Object Type -eq 0x1000000; $mapped = $r | Where-Object Type -eq 0x40000; $priv = $r | Where-Object Type -eq 0x20000
$writable = { param($p) (($p -band 0xFF) -in 0x04, 0x08, 0x40, 0x80) }
$wc = $priv | Where-Object { $_.Protect -band 0x400 }
"committed: image {0} MB (written copy-on-write {1} MB) | mapped {2} MB | private {3} MB (of which write-combined GPU {4} MB)" -f (& $mb ($image | Measure-Object Size -Sum).Sum), (& $mb ($image | Where-Object { & $writable $_.Protect } | Measure-Object Size -Sum).Sum), (& $mb ($mapped | Measure-Object Size -Sum).Sum), (& $mb ($priv | Measure-Object Size -Sum).Sum), (& $mb ($wc | Measure-Object Size -Sum).Sum)
"-- writable image sections by module (counted as private commit)"
$image | Where-Object { & $writable $_.Protect } | Group-Object Module | ForEach-Object { [pscustomobject]@{ MB = & $mb ($_.Group | Measure-Object Size -Sum).Sum; Module = $_.Name } } | Sort-Object MB -Descending | Select-Object -First 6 | Format-Table -AutoSize | Out-String -Width 200
"-- private allocations (grouped by reservation), largest first"
$priv | Group-Object AllocBase | ForEach-Object { [pscustomobject]@{ MB = & $mb ($_.Group | Measure-Object Size -Sum).Sum; WriteCombined = [bool](($_.Group | Where-Object { $_.Protect -band 0x400 }).Count); Regions = $_.Count; Base = ('0x{0:X}' -f [long]$_.Name) } } | Sort-Object MB -Descending | Select-Object -First $Top | Format-Table -AutoSize | Out-String -Width 200
