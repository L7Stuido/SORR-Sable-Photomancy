from pathlib import Path
from hashlib import sha256
from subprocess import run
import tempfile
import zipfile
import os
import argparse

here = Path(__file__).resolve().parent
parser = argparse.ArgumentParser(description="Build the SS43 Photomancy running audio overlay")
parser.add_argument('--classpath-file', type=Path, required=True)
parser.add_argument('--legacy', type=Path, required=True, help='Original BP101-P.nbt without running audio')
parser.add_argument('--samples', type=Path, help='Integration folder containing 候选包 and 样车')
parser.add_argument('--jdk', type=Path, default=os.environ.get('JAVA_HOME'))
args = parser.parse_args()
if not args.jdk:
    parser.error('Set JAVA_HOME or supply --jdk')
if not __debug__:
    parser.error('Run Python with assertions enabled')
base = here.parents[1] / 'dist/sable-photomancy-1.0.27-joint-blueprint-fix.1-consist-v3.2.jar'
if sha256(base.read_bytes()).hexdigest() != 'ff0e2b02072addf2834e08725d27f84166e197ee03cb87d19e91bc4432376258':
    parser.error('Expected the SS43 consist-v3.2 baseline')
cp = [path for path in args.classpath_file.read_text(encoding='utf-8-sig').strip().split(os.pathsep)
      if path and not Path(path).name.startswith('sable-photomancy-')]
jdk = args.jdk.resolve()/'bin'
checks = here/'build'
output = checks / (base.stem+'-audio.1.jar')
checks.mkdir(parents=True,exist_ok=True)
report = []

def java(program, args):
    if program == 'java':
        run([jdk/'java', *args], cwd=work, check=True)
        return
    options = work / 'options.txt'
    options.write_text('\n'.join('"'+str(a).replace('\\','/')+'"' for a in args), encoding='utf8')
    run([jdk/program, '@'+str(options)], cwd=work, check=True)

def compile_to(dest, sources, libraries):
    java('javac', ['-proc:none','--release','21','-encoding','UTF-8','-cp',os.pathsep.join(map(str,libraries)),'-d',dest,*sources])

with tempfile.TemporaryDirectory(dir=here) as tmp:
    work = Path(tmp)
    classes = work/'classes'
    compile_to(work/'tools',[here/'Inject.java'],cp)
    java('java',['-cp',os.pathsep.join([str(work/'tools'),*cp]),'Inject',base,classes])
    compile_to(classes,[here/'BlueprintAudio.java'],[base,*cp])
    candidate = work/output.name
    with zipfile.ZipFile(base) as old, zipfile.ZipFile(candidate,'w',zipfile.ZIP_DEFLATED) as jar:
        changed = {p.relative_to(classes).as_posix():p.read_bytes() for p in classes.rglob('*.class')}
        meta = 'META-INF/neoforge.mods.toml'
        changed[meta] = old.read(meta).replace(b'consist-v3.2"', b'consist-v3.2-audio.1"')
        assert len(changed)==6 and changed[meta]!=old.read(meta)
        for p in old.namelist():
            if p not in changed:
                jar.writestr(old.getinfo(p),old.read(p))
        for p,data in sorted(changed.items()):
            jar.writestr(zipfile.ZipInfo(p,(2026,12,26,0,0,0)),data,compress_type=zipfile.ZIP_DEFLATED)
    with zipfile.ZipFile(candidate) as jar, zipfile.ZipFile(base) as old:
        assert jar.testzip() is None
        assert set(jar.namelist())-set(old.namelist()) == {'dev/rew1nd/sableschematicapi/audio/BlueprintAudio.class'}
        assert all(jar.read(p)==old.read(p) for p in old.namelist() if p not in changed)
        report.append('unchanged baseline entries: '+str(len(old.namelist())-5))
    sample = args.legacy.resolve()
    compile_to(work/'test',[here/'test/Verify.java',here/'test/PacketDistributor.java'],[candidate,*cp])
    compile_to(work/'mock',[here/'test/VehicleAudioAssets.java'],[candidate,*cp])
    for mode in ['absent','mock']:
        paths = [work/'test',candidate,*cp]
        if mode=='mock':
            paths.insert(0,work/'mock')
        java('java',['-ea','-Xverify:all','-cp',os.pathsep.join(map(str,paths)),'Verify',mode,sample,work/'result.txt'])
        report.append((work/'result.txt').read_text(encoding='utf8'))
    if args.samples:
        shared = args.samples.resolve()
        dp = next((shared/'候选包').glob('Shanhaii*.jar'))
        sources = [here/'test/Samples.java',here/'test/CacheProbe.java']
        loco = next((shared/'候选包').glob('loco-sound*.jar'))
        deps = Path.home()/'.gradle/caches/modules-2/files-2.1/org.lwjgl'
        lwjgl = [next((deps/lib/'3.3.3').glob(f'*/{lib}-3.3.3{classifier}.jar'))
                 for lib in ('lwjgl','lwjgl-stb') for classifier in ('','-natives-windows')]
        libs = [work/'test',candidate,dp,loco,*lwjgl,*cp]
        compile_to(work/'test',sources,libs)
        java('java',['-ea','-cp',os.pathsep.join(map(str,libs)),'Samples',shared/'样车',sample,work/'samples.txt'])
        report.extend((work/'samples.txt').read_text(encoding='utf8').splitlines())
        report.append('DP '+sha256(dp.read_bytes()).hexdigest())
        report.append('loco-sound '+sha256(loco.read_bytes()).hexdigest())
    report.append(sha256(candidate.read_bytes()).hexdigest()+'  '+candidate.name)
    print('\n'.join(report))
    candidate.replace(output)
    (checks/'checks.txt').write_text('\n'.join(report)+'\n',encoding='utf8')
