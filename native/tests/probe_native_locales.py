import json, os, re, shutil, subprocess
from pathlib import Path
repo=Path(__file__).resolve().parents[2]
compiler=shutil.which("native-image.cmd" if os.name == "nt" else "native-image")
if compiler is None:
    raise RuntimeError("native-image must be on PATH")
executable_suffix=".exe" if os.name == "nt" else ""

root=repo/'build/native-locale-probe';root.mkdir(parents=True,exist_ok=True)
source=root/'LocaleProbe.java'
source.write_text('import java.text.*; import java.util.*; public class LocaleProbe { public static void main(String[] args) { Locale locale=Locale.forLanguageTag(args[0]); String value=DateFormatSymbols.getInstance(locale).getMonths()[0]+"|"+DecimalFormatSymbols.getInstance(locale).getDecimalSeparator(); System.out.println(value.codePoints().mapToObj(Integer::toHexString).collect(java.util.stream.Collectors.joining("-"))); } }',encoding='utf-8')
subprocess.run(['javac','-d',str(root),str(source)],check=True)
tags=['it-IT','ja-JP','ar-EG','zh-CN','en-US','fr-FR']
expected={tag:subprocess.check_output(['java','-cp',str(root),'LocaleProbe',tag],text=True,encoding='utf-8').strip() for tag in tags}
old=subprocess.check_output(['git','show','d12139aa75bfa398ed20360247de06064f4cadb3:build.gradle.kts'],cwd=repo,text=True)
new=(repo/'build.gradle.kts').read_text()
result={'expected':expected,'modes':{}}
for mode,args in [('before',old),('after',new)]:
    options=re.findall(r'"(-H:(?:IncludeLocales=[^"]+|\+IncludeAllLocales))"', args)
    assert len(options)==1, options
    option=options[0]
    command=[compiler,'-J-Xmx3g','--parallelism=2',option,'-cp',str(root),'-o',str(root/mode)]
    subprocess.run([*command,'LocaleProbe'],check=True)
    actual={tag:subprocess.check_output([str(root/(mode+executable_suffix)),tag],text=True,encoding='utf-8').strip() for tag in tags}
    result['modes'][mode]={'option':option,'actual':actual,'mismatches':[tag for tag in tags if actual[tag]!=expected[tag]]}
(root/'result.json').write_text(json.dumps(result,indent=2,ensure_ascii=False),encoding='utf-8')
print(json.dumps(result,indent=2,ensure_ascii=False))
assert result['modes']['before']['mismatches']
assert not result['modes']['after']['mismatches']
