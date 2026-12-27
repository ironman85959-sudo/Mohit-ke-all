c=open('rt/live.rules').read()
def sub(a,b):
    global c
    assert c.count(a)>=1,a
    c=c.replace(a,b,1)
sub('// ---------- users ----------','''function canReach(p) {
    return p == request.auth.uid
      || !exists(/databases/$(db)/documents/users/$(p))
      || get(/databases/$(db)/documents/users/$(p)).data.get('minor', false) != true
      || request.auth.uid in get(/databases/$(db)/documents/users/$(p)).data.get('following', []);
  }

  // ---------- users ----------''')
sub("return n.get('verified', false) == o.get('verified', false)","return (o.get('minor', false) != true || n.get('minor', false) == true)\n      && n.get('verified', false) == o.get('verified', false)")
sub("&& clean(request.resource.data.get('text',''));\n      allow update: if live() && request.auth.uid in c.split('_')","&& clean(request.resource.data.get('text',''))\n        && canReach(c.split('_')[0]) && canReach(c.split('_')[1]);\n      allow update: if live() && request.auth.uid in c.split('_')")
sub("&& request.resource.data.members.size() <= 12\n","""&& request.resource.data.members.size() <= 12
      && (request.resource.data.get('gid', '') == ''
        ? request.resource.data.members.size() == 2
          && canReach(request.resource.data.members[0]) && canReach(request.resource.data.members[1])
        : request.resource.data.members.hasOnly(get(/databases/$(db)/documents/groups/$(request.resource.data.gid)).data.members))
""")
open('rt/live.rules','w').write(c)
