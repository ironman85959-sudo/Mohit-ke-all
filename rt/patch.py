import re
c=open('rt/live.rules').read()
def sub(a,b,n=1):
    global c
    assert c.count(a)>=1,a
    c=c.replace(a,b,n)
for col in ['posts','reels','stories','dreams']:
    i=c.index('match /%s/{' % col); j=c.index('allow update: if live() && (mine(resource.data) || admin()',i)
    c=c[:j]+c[j:].replace('(mine(resource.data) || admin()','((mine(resource.data) && mine(request.resource.data)) || admin()',1)
i=c.index('match /users/{u} {')
c=c[:i]+c[i:].replace("allow create: if live() && u == request.auth.uid;","allow create: if live() && u == request.auth.uid && (admin() || request.resource.data.get('verified', false) == false);",1).replace("allow delete: if ok() && (u == request.auth.uid || admin());","allow delete: if ok() && (admin() || (u == request.auth.uid && resource.data.get('suspended', false) == false && resource.data.get('strikes', 0) < 2));",1)
assert "get('verified', false) == false" in c and 'resource.data.get(\'strikes\', 0) < 2' in c
open('rt/live.rules','w').write(c)
