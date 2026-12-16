"""Build using a JDK 17 and Google's SDK platform/build-tools. No Gradle dependencies.
Usage: python build.py --jdk JDK_FOLDER --tools BUILD_TOOLS_FOLDER --platform ANDROID_PLATFORM_FOLDER
Signing key lives outside the delivery folder; preserve it for compatible updates.
"""
import argparse,os,subprocess,zipfile,secrets,json,tempfile,shutil
from pathlib import Path

def main():
    parser=argparse.ArgumentParser()
    for name in ('jdk','tools','platform'): parser.add_argument('--'+name,required=True)
    parser.add_argument('--signing-dir',required=True)
    args=parser.parse_args()
    project_dir=Path(__file__).resolve().parent
    source=project_dir
    jdk,tools,platform=(Path(getattr(args,k)).resolve() for k in ('jdk','tools','platform'))
    build=Path(tempfile.gettempdir())/'campus-android-build-v16'
    build.mkdir(parents=True,exist_ok=True)
    # Google's native Windows resource tools require an ASCII staging path.
    staged=build/'source'
    shutil.copytree(source,staged,dirs_exist_ok=True)
    source=staged
    shutil.copy2(platform/'android.jar',build/'android.jar')
    platform=build
    env=dict(os.environ,JAVA_HOME=str(jdk));env['PATH']=str(jdk/'bin')+os.pathsep+env['PATH']
    def run(*cmd):
        subprocess.run([str(c) for c in cmd],check=True,env=env)
    classes=build/'classes';classes.mkdir(exist_ok=True)
    run(jdk/'bin/javac.exe','-encoding','UTF-8','--release','8','-cp',platform/'android.jar','-d',classes,*source.glob('java/cn/campus/helper/*.java'))
    resources=build/'resources.zip'
    run(tools/'aapt2.exe','compile','--dir',source/'res','-o',resources)
    unsigned=build/'unsigned.apk'
    run(tools/'aapt2.exe','link','-I',platform/'android.jar','--manifest',source/'AndroidManifest.xml','-o',unsigned,resources)
    dex=build/'dex';dex.mkdir(exist_ok=True)
    run(jdk/'bin/java.exe','-cp',tools/'lib/d8.jar','com.android.tools.r8.D8','--release','--min-api','26','--lib',platform/'android.jar','--output',dex,*classes.rglob('*.class'))
    with zipfile.ZipFile(unsigned,'a',zipfile.ZIP_DEFLATED) as z:
        for p in dex.glob('*.dex'):z.write(p,p.name)
    aligned=build/'aligned.apk'
    run(tools/'zipalign.exe','-f','-p','4',unsigned,aligned)
    signing=Path(args.signing_dir).resolve();signing.mkdir(parents=True,exist_ok=True)
    secrets_file=signing/'signing.json'
    key=signing/'campus-release.jks'
    if not secrets_file.exists():secrets_file.write_text(json.dumps({'password':secrets.token_urlsafe(32)}),encoding='utf-8')
    secret=json.loads(secrets_file.read_text(encoding='utf-8'))['password']
    # Environment variables avoid printing signing passwords in command lines or logs.
    env['CAMPUS_KEY_PASSWORD']=secret
    if not key.exists():
        run(jdk/'bin/keytool.exe','-genkeypair','-keystore',key,'-storepass:env','CAMPUS_KEY_PASSWORD','-keypass:env','CAMPUS_KEY_PASSWORD','-alias','campus','-keyalg','RSA','-keysize','3072','-validity','10000','-dname','CN=Campus Helper Local Release, O=Personal Tool, C=CN')
    apk=project_dir/'校园网助手1.15.apk'
    if apk.exists(): apk.unlink()
    signed=build/'signed.apk'
    run(jdk/'bin/java.exe','-jar',tools/'lib/apksigner.jar','sign','--ks',key,'--ks-key-alias','campus','--ks-pass','env:CAMPUS_KEY_PASSWORD','--key-pass','env:CAMPUS_KEY_PASSWORD','--v4-signing-enabled','false','--out',signed,aligned)
    run(jdk/'bin/java.exe','-jar',tools/'lib/apksigner.jar','verify','--verbose','--print-certs',signed)
    run(tools/'zipalign.exe','-c','4',signed)
    shutil.copy2(signed,apk)
    print('Built:',apk)

if __name__=='__main__':main()
