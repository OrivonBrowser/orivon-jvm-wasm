#!/usr/bin/env python3
# run.py <host folder> <label> [--env K=V] [--node opt] -- Class args : one run of Java; wall and cpu seconds, highest commit (Committed_AS rise), highest RSS
import sys, os, subprocess, time, threading, signal
host, label = sys.argv[1:3]; cut = sys.argv.index('--'); opts = sys.argv[3:cut]; args = sys.argv[cut+1:]
envs=[]; node=[]
for i in range(0, len(opts), 2):
    if opts[i]=='--env': envs.append(opts[i+1])
    elif opts[i]=='--node': node.append(opts[i+1])
def mem(k):
    for l in open('/proc/meminfo'):
        if l.startswith(k+':'): return int(l.split()[1])/1024
R='/tmp/rest-win/root'; h='/usr/lib/jvm/orivon'
cmd=['node','--experimental-wasm-exnref',*node,host+'/scripts/wasix-run.mjs',*(['--engine-stack','8'] if 'engine-stack' in open(host+'/scripts/wasix-run.mjs').read() else []),'--dir',R,'--cwd','/work','--path',h+'/bin/java','--argv0',h+'/bin/java']
for e in ['JAVA_HOME='+h,'HOME=/home','TMPDIR=/tmp','PWD=/work','LANG=C.UTF-8','TZ=UTC','PATH='+h+'/bin:/usr/bin:/bin','ORIVON_PREEMPT=0']: cmd+=['--env',e]
cmd+=[R+h+'/bin/java','-XX:+UseSerialGC','-Xmx512m','-Xss1m','-cp','/app/t.jar',*args]
env=dict(os.environ); env.pop('JAVA_TOOL_OPTIONS',None)
for e in envs: k,v=e.split('=',1); env[k]=v
LOG=f'/tmp/rest-win/commit-{os.getpid()}.log'
if os.environ.get('COMMIT'): env['LD_PRELOAD']='/tmp/rest-win/commit.so'; env['COMMIT_LIMIT_MB']=os.environ['COMMIT']; env['COMMIT_LOG']=LOG
c0=mem('Committed_AS'); t=time.time()
limit=float(os.environ.get('LIMIT','400'))
p=subprocess.Popen(cmd,env=env,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True)
top=[0,0,0,0,0]; stop=False
def watch():
    while not stop:
        top[0]=max(top[0],mem('Committed_AS')-c0)
        try:
            s={l.split(':')[0]:l.split()[1] for l in open(f'/proc/{p.pid}/status') if l.startswith(('VmRSS','VmData','RssAnon','Threads','VmSwap'))}
            top[1]=max(top[1],int(s['VmRSS'])/1024); top[2]=max(top[2],int(s['Threads'])); top[3]=max(top[3],int(s['VmSwap'])/1024); top[4]=max(top[4],int(s['VmData'])/1024)
        except Exception: pass
        time.sleep(0.05)
w=threading.Thread(target=watch); w.start()
k=threading.Timer(limit,lambda:p.kill()); k.start()
out=p.stdout.read(); rc=p.wait(); k.cancel(); stop=True; w.join()
wall=time.time()-t; ru=__import__('resource').getrusage(__import__('resource').RUSAGE_CHILDREN)
times=' '.join(l[5:].strip() for l in out.splitlines() if l.startswith('TIME') and '@' not in l)
bad=[l for l in out.splitlines() if not l.startswith('TIME')][-2:]
import glob
w=sorted((open(f).read().strip() for f in glob.glob(LOG+'.*')),key=lambda l:-int(l.split()[1])); win=w[0] if w else ''
print(f'{label:10s} rc {rc} wall {wall:6.1f} cpu {ru.ru_utime+ru.ru_stime:6.1f} (sys {ru.ru_stime:.1f}) {win} | {top[0]:6.0f} rss {top[1]:5.0f} swap {top[3]:5.0f} thr {top[2]} | {times} | {" / ".join(bad)[:200]}',flush=True)
open(f'/tmp/rest-win/last-{label}.log','w').write(out)
