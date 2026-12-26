c=open('rt/live.rules').read()
def sub(a,b):
    global c
    assert a in c,a
    c=c.replace(a,b,1)
sub('// ---------- users ----------','function onlyMine(f) {\n    let a = resource.data.get(f, []).toSet();\n    let b = request.resource.data.get(f, []).toSet();\n    return a.difference(b).hasOnly([request.auth.uid]) && b.difference(a).hasOnly([request.auth.uid]);\n  }\n\n  // ---------- users ----------')
for col in ['posts','reels','stories']:
    i=c.index('match /%s/{' % col); j=c.index('|| keys().hasOnly([',i)
    c=c[:j]+"|| (onlyMine('likes') && onlyMine('views') && keys().hasOnly(["+c[j+len('|| keys().hasOnly(['):].replace(']));',"])));",1)
sub("hasOnly(['coins','lastRef'])","hasOnly(['coins','lastRef','refCount'])\n        && (ru == request.auth.uid\n          ? request.resource.data.get('refCount', 0) == resource.data.get('refCount', 0)\n          : request.resource.data.get('refCount', 0) == resource.data.get('refCount', 0) + 1\n            && request.resource.data.refCount <= 10)")
open('rt/live.rules','w').write(c)
