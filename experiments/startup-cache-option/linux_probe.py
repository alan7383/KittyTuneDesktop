import argparse, hashlib, json, os, shutil, signal, statistics, subprocess, time
from pathlib import Path

parser=argparse.ArgumentParser()
parser.add_argument('--image',required=True,type=Path)
parser.add_argument('--output',required=True,type=Path)
args=parser.parse_args()
image=args.image.resolve();out=args.output.resolve();out.mkdir(exist_ok=False)
assert os.environ.get('DISPLAY'), 'A dedicated Xvfb display is required'
cfg=next(image.rglob('KittyTune.cfg'))
original=next(p for p in image.rglob('KittyTune') if p.is_file() and p.parent.name=='bin')
launcher=original.with_name('KittyTuneCacheProbe')
shutil.copy2(original,launcher)
shutil.copy2(cfg,cfg.with_name('KittyTuneCacheProbe.cfg'))
cache=out/'cache/startup.aot';cache.parent.mkdir()
configuration=out/'recording.aotconfig'
results=[]

def save(path,value): path.write_text(json.dumps(value,indent=2))

def profile(folder):
    target=folder/'profile'
    for name in ['config','local','home','temp','data','cache','roaming/KittyTune']:
        (target/name).mkdir(parents=True,exist_ok=True)
    prefs=dict(has_completed_setup=True,protected_tracks_announced=True,
               audio_cache_remux_version=2,background_playback_shortcuts=False,
               discord_rpc_enabled=False,proxy_enabled=True,proxy_host='127.0.0.1',proxy_port=9,proxy_type='HTTP')
    # Config.kt uses APPDATA when present; XDG/HOME remain isolated as well.
    for name,value in [('prefs.json',prefs),('soundtune_auth.json',{'is_guest_mode':True}),
                       ('kitty_pet.json',{'announced':True}),('whats_new.json',{'seen':'2026-11-together'})]:
        save(target/'roaming/KittyTune'/name,value)
    env={k:v for k,v in os.environ.items() if k not in ['JAVA_TOOL_OPTIONS','JDK_JAVA_OPTIONS','_JAVA_OPTIONS']}
    env.update(APPDATA=str(target/'roaming'),LOCALAPPDATA=str(target/'local'),HOME=str(target/'home'),
               XDG_CONFIG_HOME=str(target/'config'),XDG_DATA_HOME=str(target/'data'),XDG_CACHE_HOME=str(target/'cache'),
               TMPDIR=str(target/'temp'),SKIKO_RENDER_API='SOFTWARE_COMPAT')
    return target,env

def invoke(label,mode,archive=cache,training=True,exe=None,expect_cache=None,seed_default=False):
    folder=out/label;folder.mkdir()
    target,env=profile(folder)
    if seed_default:
        destination=target/'home/.cache/KittyTune/startup-cache/current.aot'
        destination.parent.mkdir(parents=True);os.link(cache,destination)
    executable=exe or launcher
    flags=['-XX:AOTMode='+mode,'-Xlog:aot=info','-Dkittytune.startuplog=true',
           '-Duser.home='+str(target/'home'),'-Djava.io.tmpdir='+str(target/'temp'),
           '-Djpackage.app-path='+str(executable),'-Dskiko.renderApi=SOFTWARE_COMPAT']
    if mode in ['record','create']: flags+=['-XX:AOTConfiguration='+str(configuration)]
    if mode!='record' and archive is not None: flags+=['-XX:AOTCache='+str(archive)]
    if training: flags+=['-Dkittytune.trainStartupCache=true']
    env['JAVA_TOOL_OPTIONS']=' '.join('"'+arg+'"' for arg in flags)
    started=time.monotonic();proc=None;elapsed=None
    with (folder/'stdout.log').open('w') as stdout,(folder/'stderr.log').open('w') as stderr:
        try:
            proc=subprocess.Popen([str(executable)],cwd=folder,env=env,stdout=stdout,stderr=stderr,
                                  start_new_session=True)
            if training or mode=='create':
                while proc.poll() is None:
                    errors=(folder/'stderr.log').read_text(errors='replace')
                    assert 'Error was captured in composition' not in errors, label+': composition failed; see stderr'
                    assert time.monotonic()-started<600, label+': timed out'
                    time.sleep(.25)
                assert proc.returncode==0, f'{label}: exited {proc.returncode}'
                elapsed=time.monotonic()-started
            else:
                while time.monotonic()-started<90:
                    logs=list(target.rglob('startup.log'))
                    text='\n'.join(p.read_text(errors='replace') for p in logs)
                    if 'window content drawn' in text and 'router: composing main screen' in text:
                        windows=subprocess.run(['xwininfo','-root','-tree'],capture_output=True,text=True,check=True).stdout
                        if 'KittyTune' in windows:
                            elapsed=time.monotonic()-started;break
                    assert proc.poll() is None, f'{label}: app exited'
                    time.sleep(.025)
                assert elapsed is not None, label+': main-screen endpoint timed out'
                time.sleep(3)
        finally:
            if proc:
                try: os.killpg(proc.pid,signal.SIGTERM)
                except ProcessLookupError: pass
                try: proc.wait(timeout=5)
                except subprocess.TimeoutExpired:
                    os.killpg(proc.pid,signal.SIGKILL);proc.wait()
    output=(folder/'stdout.log').read_text(errors='replace')+(folder/'stderr.log').read_text(errors='replace')
    active='Using AOT-linked classes: true' in output
    if mode!='create' and training: assert 'KittyTune startup cache training finished' in output, label+': training endpoint missing'
    if expect_cache is not None: assert active==expect_cache, label+': unexpected cache state'
    row=dict(label=label,seconds=elapsed,cache_linked=active,passed=True)
    results.append(row);save(out/'samples.json',results);print(json.dumps(row),flush=True)
    return row

try:
    info=subprocess.run(['xdpyinfo'],capture_output=True,text=True,check=True).stdout
    save(out/'environment.json',dict(display=os.environ['DISPLAY'],machine=os.uname().machine,
                                    kernel=os.uname().release,xserver=info[:1000],
                                    fixture='official release; software renderer; private Xvfb and D-Bus; isolated offline guest'))
    invoke('record','record')
    invoke('create','create')
    invoke('strict-validation','on',expect_cache=True)
    for mode in ['off','on']: invoke('warmup-'+mode,'on' if mode=='on' else 'auto',archive=cache if mode=='on' else None,training=False,expect_cache=mode=='on')
    for i in range(6):
        for mode in (['off','on'] if i%2==0 else ['on','off']):
            invoke(f'pair-{i}-{mode}','on' if mode=='on' else 'auto',archive=cache if mode=='on' else None,training=False,expect_cache=mode=='on')
    env_launcher=launcher.with_name('KittyTuneEnvProbe');shutil.copy2(launcher,env_launcher)
    content=cfg.read_text().replace('[JavaOptions]','[JavaOptions]\njava-options=-XX:AOTCache=$HOME/.cache/KittyTune/startup-cache/current.aot')
    cfg.with_name('KittyTuneEnvProbe.cfg').write_text(content)
    invoke('native-environment-expansion','on',archive=None,exe=env_launcher,expect_cache=True,seed_default=True)
    relocated=out/'read-only-image'
    shutil.copytree(image,relocated,copy_function=os.link)
    for path in sorted(relocated.rglob('*'),key=lambda p:len(p.parts),reverse=True):
        if path.is_file():
            # Break links before changing permissions or timestamps.
            temp=path.with_name(path.name+'.copy');shutil.copy2(path,temp);os.replace(temp,path)
            path.chmod(0o444|(path.stat().st_mode&0o111))
        elif path.is_dir():path.chmod(0o555)
    relocated.chmod(0o555)
    moved=relocated/launcher.relative_to(image)
    invoke('read-only-relocated','on',exe=moved,expect_cache=True)
    invoke('missing-cache','auto',archive=out/'missing.aot',expect_cache=False)
    corrupt=out/'corrupt.aot';corrupt.write_bytes(b'not an archive\n')
    invoke('corrupt-cache','auto',archive=corrupt,expect_cache=False)
    mains=list(cfg.parent.glob('KittyTune*.jar'))
    assert len(mains)==1, 'Expected one packaged main JAR: '+str(mains)
    main=mains[0]
    old=main.stat().st_mtime;os.utime(main,(old+60,old+60))
    invoke('stale-jar','auto',expect_cache=False)
    pairs=[r for r in results if r['label'].startswith('pair-')]
    medians={mode:statistics.median(r['seconds'] for r in pairs if r['label'].endswith('-'+mode)) for mode in ['off','on']}
    save(out/'summary.json',dict(state='PASSED',medians=medians,cache_bytes=cache.stat().st_size,
                                cache_sha256=hashlib.sha256(cache.read_bytes()).hexdigest(),results=results,
                                limitation='GitHub runner with software graphics, not a physical Linux desktop performance claim'))
except Exception as error:
    save(out/'failure.json',dict(error=repr(error)))
    raise
