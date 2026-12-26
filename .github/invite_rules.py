exec(open('.github/gift_rules.py').read().split("rel=call(")[0])
rel=call(P+'/releases/cloud.firestore')
f=call(rel['rulesetName'])['source']['files'][0]
c=f['content'].rstrip()
assert 'referrals' not in c and c.endswith('}')
block='''
    // ===== INVITE REWARD =====
    function refWallet(u, ref) {
      let a = get(/databases/$(db)/documents/wallets/$(u)).data;
      let b = getAfter(/databases/$(db)/documents/wallets/$(u)).data;
      return b.coins == a.coins + 20 && b.lastRef == ref;
    }
    match /referrals/{nu} {
      allow read: if request.auth != null && request.auth.uid == nu;
      allow create: if live() && request.auth.uid == nu
        && request.resource.data.keys().hasOnly(['inviter','at'])
        && request.resource.data.inviter != nu
        && !('lastClaim' in get(/databases/$(db)/documents/wallets/$(nu)).data)
        && refWallet(nu, nu) && refWallet(request.resource.data.inviter, nu);
    }
    match /wallets/{ru} {
      allow update: if live()
        && request.resource.data.diff(resource.data).affectedKeys().hasOnly(['coins','lastRef'])
        && !exists(/databases/$(db)/documents/referrals/$(request.resource.data.lastRef))
        && existsAfter(/databases/$(db)/documents/referrals/$(request.resource.data.lastRef))
        && request.resource.data.coins == resource.data.coins + 20
        && ((ru == request.auth.uid && request.resource.data.lastRef == ru)
          || (request.resource.data.lastRef == request.auth.uid
              && getAfter(/databases/$(db)/documents/referrals/$(request.auth.uid)).data.inviter == ru));
    }
'''
c=c[:-1].rstrip(); assert c.endswith('}')
c=c[:-1]+block+'  }\n}\n'
new=call(P+'/rulesets',{'source':{'files':[{'name':f['name'],'content':c}]}})['name']
call(P+'/releases/cloud.firestore',{'release':{'name':rel['name'],'rulesetName':new}},'PATCH')
print('::notice::deployed '+new+' previous '+rel['rulesetName'])
