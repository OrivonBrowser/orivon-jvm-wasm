# steady.py host n secs: Idle n; at secs-1: memory by kind
import subprocess,sys,time,os,re,collections
host,n,secs=sys.argv[1],sys.argv[2],int(sys.argv[3])
src=open('/tmp/rest-win/run.py').read()
ns={}; pre=src[src.index("R='/tmp"):src.index("env=dict(")]
sys.argv=[ 'x',host,'l','--']; args=['Idle',n,str(secs)]; node=sys.argv[4:]; exec(pre)
env=dict(os.environ); env.pop('JAVA_TOOL_OPTIONS',None)
p=subprocess.Popen(cmd,env=env,stdout=subprocess.PIPE,text=True); 
for l in p.stdout:
    if l.startswith('up'): break
time.sleep(secs-1.5)
k=collections.Counter(); c=collections.Counter(); cur=None
for l in open(f'/proc/{p.pid}/smaps'):
    m=re.match(r'([0-9a-f]+)-([0-9a-f]+) (\S+) \S+ \S+ \d+\s*(.*)',l)
    if m:
        a,b=int(m[1],16),int(m[2],16); size=b-a; perm=m[3]; name=m[4]
        if 'x' in perm: cur='code '+('file' if name else 'made')
        elif 's' in perm or 'shm' in name: cur='shared'
        elif name=='[heap]': cur='malloc main'
        elif name: cur='files'
        elif 0x7f0000000000<=a and a%(64<<20)==0 and 'rw' in perm: cur='malloc arenas'
        elif a%(256<<10)==0 and size<=(256<<10) : cur='v8 pages'
        elif size>(64<<20): cur='big anon'
        else: cur='anon other'
    elif l.startswith('Pss:'): k[cur]+=int(l.split()[1]); c[cur]+=1
st=open(f'/proc/{p.pid}/stat').read().split(); 
print(host.split('/')[-1],'PSS MB',round(sum(k.values())/1024),{a:round(b/1024) for a,b in k.most_common()},'cpu',(int(st[13])+int(st[14]))/100,flush=True)
p.stdout.read(); p.wait()
