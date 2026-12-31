"""scan.py <file.wat>: tail calls that hand on an address in the frame they give back."""
import re,sys
tok=re.compile(r'"(?:[^"\\]|\\.)*"|[()]|[^\s()"]+')
def parse(t):
    st=[[]]
    for m in tok.finditer(t):
        x=m[0]
        if x=='(': st.append([])
        elif x==')': n=st.pop(); st[-1].append(n)
        else: st[-1].append(x)
    return st[0][0]
def funcs(p):
    buf=None
    for l in open(p,errors='replace'):
        if l.startswith(' (func '): buf=[l]
        elif buf is not None: buf.append(l)
        else: continue
        if l.startswith(' )'): yield ''.join(buf); buf=None
SP=sys.argv[2] if len(sys.argv)>2 else None
tot=ind=bad=0; names=[]
for t in funcs(sys.argv[1]):
    if 'return_call' not in t: continue
    n=len(re.findall(r'\(return_call',t)); tot+=n
    f=parse(t); name=f[1]
    F={}
    def isframe(e):
        if not isinstance(e,list) or not e: return False
        if e[0]=='local.get': return e[1] in F
        if e[0]=='local.tee': return isframe(e[2])
        if e[0] in('i32.add','i32.or','i32.and'): return any(isframe(x) for x in e[1:])
        if e[0]=='i32.sub': return isframe(e[1])
        if e[0]=='global.get': return e[1]==SP
        if e[0]=='select': return any(isframe(x) for x in e[1:3+1])
        if e[0] in('if','block','loop'): return isframe(e[-1])
        return False
    def walk(e,fn):
        fn(e)
        for x in e:
            if isinstance(x,list): walk(x,fn)
    ch=[1]
    def setf(e):
        if e and e[0] in('local.set','local.tee') and e[1] not in F and isframe(e[2]): F[e[1]]=1; ch[0]=1
    while ch[0]: ch[0]=0; walk(f,setf)
    if not F: continue
    def look(e):
        global bad
        if e and e[0] in('return_call','return_call_indirect'):
            a=e[2:] if e[0]=='return_call' else [x for x in e[1:] if isinstance(x,list) and x[0]!='type']
            if any(isframe(x) for x in a):
                bad+=1; names.append((name,e[1] if e[0]=='return_call' else 'indirect',[i for i,x in enumerate(a) if isframe(x)]))
    walk(f,look)
print(sys.argv[1],'tail calls',tot,'with an address of the frame',bad)
for n in names: print(*n)
