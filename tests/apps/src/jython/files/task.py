import sys, re, json, collections, itertools, threading
def fib(n): return n if n < 2 else fib(n-1) + fib(n-2)
print(fib(22))
print(sum(i*i for i in range(200000)))
c = collections.Counter("abracadabra" * 300); print(c.most_common(3))
print(list(itertools.permutations("abc"))[:4])
class A(object):
    def __init__(self, x): self.x = x
    def __repr__(self): return "A(%d)" % self.x
print(sorted([A(i % 7) for i in range(12)], key=lambda a: a.x))
out = []
ts = [threading.Thread(target=lambda i=i: out.append(i * sum(range(1000)))) for i in range(4)]
[t.start() for t in ts]; [t.join() for t in ts]; print(sorted(out))
print(json.dumps({"a": [1, 2.5, None, True]}, sort_keys=True))
print(re.findall(r"(\w+)=(\d+)", "a=1 b=22"))
print(2 ** 200)
try:
    1 / 0
except ZeroDivisionError as e:
    print("caught %s" % e)
