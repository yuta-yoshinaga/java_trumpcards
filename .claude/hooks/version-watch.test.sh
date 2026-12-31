#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
export ROOT="$root" TMP="$tmp"
echo 'version-watch:'
python3 -I - <<'PY'
import importlib.util, json, os, pathlib, subprocess, sys
sys.dont_write_bytecode=True
root=pathlib.Path(os.environ['ROOT']); tmp=pathlib.Path(os.environ['TMP'])
script=root/'scripts/check_versions.py'; fixture=tmp/'root'; data=tmp/'data'
fixture.mkdir(); data.mkdir()
(fixture/'scripts').mkdir(); (fixture/'.github/workflows').mkdir(parents=True)
(fixture/'scripts/mvn.sh').write_text('jdk=25\n')
(fixture/'pom.xml').write_text('<release>25</release>\n<artifactId>webapp-runner</artifactId>\n<version>10.1.63.0</version>')
(fixture/'Dockerfile').write_text('FROM maven:3-eclipse-temurin-25@sha256:x\nFROM eclipse-temurin:25-jre-alpine@sha256:y\n')
(fixture/'.github/workflows/api-docs.yml').write_text('          DOXYGEN_VERSION: 1.18.0\n')
def put(java=None, tomcat=None, release=None):
    java=java or [{'cycle':'25','lts':True,'eol':'2033-09-30','releaseDate':'2025-09-16'}, {'cycle':'27','lts':False,'eol':'2027-03-09','releaseDate':'2026-09-22'}]
    tomcat=tomcat or [{'cycle':'10.1','eol':False}]
    release=release or {'tag_name':'Release_1_18_0','published_at':'2026-12-29T00:00:00Z','assets':[]}
    for name,obj in [('eclipse-temurin',java),('tomcat',tomcat),('doxygen',release)]: (data/f'{name}.json').write_text(json.dumps(obj))
def run(expect=0, contains=None, today='2027-01-01'):
    p=subprocess.run([sys.executable,'-I',str(script),'--today',today,'--data-dir',str(data),'--root',str(fixture)],capture_output=True,text=True)
    assert p.returncode==expect,(p.returncode,p.stdout,p.stderr)
    if contains is not None: assert contains in p.stdout,(contains,p.stdout)
    return p.stdout
new={'tag_name':'Release_1_19_0','published_at':'2026-12-29T22:36:35Z','assets':[{'name':'doxygen-1.19.0.linux.bin.tar.gz','digest':'sha256:'+'a'*64}]}
put(release=new); assert run()==''
put(java=[{'cycle':'25','lts':True,'eol':'2033-09-30','releaseDate':'2025-09-16'},{'cycle':'29','lts':True,'eol':False,'releaseDate':'2026-12-31'}]); assert '29' in run(contains='29')
put(java=[{'cycle':'25','lts':True,'eol':'2033-09-30','releaseDate':'2025-09-16'},{'cycle':'29','lts':True,'eol':False,'releaseDate':'2027-01-02'}]); assert run()==''
for days, wanted in [(200,True),(400,False)]:
    date=(__import__('datetime').date(2027,1,1)+__import__('datetime').timedelta(days=days)).isoformat()
    put(java=[{'cycle':'25','lts':True,'eol':date,'releaseDate':'2025-09-16'}]); out=run(); assert ('Java `25`' in out)==wanted,out
put(tomcat=[{'cycle':'10.1','eol':'2026-12-31'}]); assert 'Tomcat `10.1`: サポート終了済み' in run()
put(tomcat=[{'cycle':'10.1','eol':False}]); assert 'Tomcat' not in run()
sha='a'*64
rel={'tag_name':'Release_1_19_0','published_at':'2026-12-25T00:00:00Z','assets':[{'name':'doxygen-1.19.0.linux.bin.tar.gz','digest':'sha256:'+sha}]}
put(release=rel); out=run(); assert '1.19.0' in out and sha in out
rel['published_at']='2026-12-26T00:00:00Z'; put(release=rel); assert run()==''
rel['tag_name']='Release_1_9_0'; rel['published_at']='2026-12-20T00:00:00Z'; put(release=rel); assert run()==''
(fixture/'Dockerfile').write_text('FROM maven:3-eclipse-temurin-25@sha256:x\nFROM eclipse-temurin:26-jre-alpine@sha256:y\n'); put(); run(1)
(fixture/'Dockerfile').write_text('FROM maven:3-eclipse-temurin-25@sha256:x\nFROM eclipse-temurin:25-jre-alpine@sha256:y\n')
(data/'tomcat.json').write_text('{'); run(1)
(data/'tomcat.json').unlink(); run(1)
put(release={'tag_name':'Release_1_19_0','published_at':'2026-12-20T00:00:00Z','assets':[{'name':'doxygen-1.19.0.linux.bin.tar.gz'}]}); run(1)
# Read the versions of this repository. Their values change with each update, so only check that they are found.
spec=importlib.util.spec_from_file_location('check_versions',script); module=importlib.util.module_from_spec(spec); spec.loader.exec_module(module)
assert set(module.read_current(root))=={'java','tomcat','doxygen'}
print('  ok    version checks: lifecycle, LTS, Doxygen, errors, actual repository')
PY

mkdir -p "$tmp/bin"
cat > "$tmp/bin/gh" <<'GH'
#!/usr/bin/env python3
import json, os, sys
args=sys.argv[1:]
with open(os.environ['GH_LOG'],'a') as f: f.write(json.dumps(args)+'\n')
if args[:3]==['issue','list','--state']: print(open(os.environ['ISSUES']).read())
elif args[:2] in (['issue','create'],['issue','edit'],['issue','comment'],['issue','close']): pass
else: sys.exit(8)
GH
chmod +x "$tmp/bin/gh"
export PATH="$tmp/bin:$PATH" GH_LOG="$tmp/log" ISSUES="$tmp/issues.json"
printf '[]\n' > "$ISSUES"
printf '## 版の更新確認\n\n- update\n' > "$tmp/body"
scripts="$root/scripts/version-issue.sh"
bash "$scripts" "$tmp/body"
python3 -I - "$tmp/log" <<'PY'
import json,sys
calls=[json.loads(line) for line in open(sys.argv[1])]
assert calls[-1][:3]==['issue','create','--title'] and calls[-1][3]=='版の更新確認',calls
PY
python3 -I - "$ISSUES" <<'PY'
import json,sys
with open(sys.argv[1],'w') as f: json.dump([{'number':42,'title':'版の更新確認','author':{'login':'app/github-actions'},'body':'## 版の更新確認\n\n- update'}],f)
PY
before=$(wc -l < "$GH_LOG")
bash "$scripts" "$tmp/body"
after=$(wc -l < "$GH_LOG")
[[ $((after-before)) == 1 ]] || { echo 'FAIL same body edited'; exit 1; }
: > "$tmp/body"
bash "$scripts" "$tmp/body"
tail -n 2 "$GH_LOG" | python3 -I -c 'import json,sys; c=[json.loads(x) for x in sys.stdin]; assert c[0][:3]==["issue","comment","42"] and c[1][:3]==["issue","close","42"],c'
echo '  ok    version issue: create, unchanged body, close'
