import json,os,urllib.request as U
API='https://firebaserules.googleapis.com/v1/';P='projects/filtrom-dd311'
def call(path,body=None,method=None):
    r=U.Request(API+path,json.dumps(body).encode() if body else None,{'Authorization':'Bearer '+os.environ['TOKEN'],'Content-Type':'application/json'},method=method)
    try: return json.load(U.urlopen(r))
    except U.HTTPError as e:
        print('::error::'+str(e.code)+' '+e.read().decode()[:600].replace('\n',' ')); raise
rel=call(P+'/releases/cloud.firestore')
f=call(rel['rulesetName'])['source']['files'][0]
c=f['content'].rstrip()
assert 'giftMove' not in c and c.endswith('}')
block='''
    // ===== GIFTS =====
    function walletPath(col, u) { return /databases/$(db)/documents/$(col)/$(u); }
    function giftMove(col, kind, u, delta) {
      let a = get(walletPath(col, u)).data;
      let b = getAfter(walletPath(col, u)).data;
      return b[kind] == a.get(kind, 0) + delta && b[kind] >= 0 && b.lastGift == giftId();
    }
    function giftWalletOk(col, kind, u) {
      let g = /databases/$(db)/documents/gifts/$(request.resource.data.lastGift);
      return request.resource.data.diff(resource.data).affectedKeys().hasOnly([kind, 'lastGift'])
        && !exists(g) && existsAfter(g) && getAfter(g).data.kind == kind
        && ((getAfter(g).data.from == u && request.auth.uid == u
              && request.resource.data[kind] == resource.data[kind] - getAfter(g).data.amount
              && request.resource.data[kind] >= 0)
          || (getAfter(g).data.to == u && getAfter(g).data.from == request.auth.uid
              && request.resource.data[kind] == resource.data.get(kind, 0) + getAfter(g).data.amount));
    }
    match /gifts/{gid} {
      allow read: if request.auth != null && (resource.data.from == request.auth.uid || resource.data.to == request.auth.uid);
      allow create: if live()
        && request.resource.data.keys().hasOnly(['from','to','kind','amount','at'])
        && request.resource.data.from == request.auth.uid
        && request.resource.data.to is string && request.resource.data.to != request.auth.uid
        && request.resource.data.kind in ['coins','diamonds']
        && request.resource.data.amount is int && request.resource.data.amount > 0
        && giftSide(gid, request.resource.data.from, -request.resource.data.amount)
        && giftSide(gid, request.resource.data.to, request.resource.data.amount);
    }
    function giftSide(gid, u, delta) {
      let kind = request.resource.data.kind;
      let col = kind == 'coins' ? 'wallets' : 'dwallets';
      let a = get(walletPath(col, u)).data;
      let b = getAfter(walletPath(col, u)).data;
      return b[kind] == a.get(kind, 0) + delta && b[kind] >= 0 && b.lastGift == gid;
    }
    match /wallets/{gu} { allow update: if live() && giftWalletOk('wallets', 'coins', gu); }
    match /dwallets/{gu} { allow update: if live() && giftWalletOk('dwallets', 'diamonds', gu); }
'''
# helper jo gid ke bina chal nahi sakta, use hata do
s=block.index('    function giftMove'); e=block.index('    function giftWalletOk')
block=block[:s]+block[e:]
c=c[:-1].rstrip(); assert c.endswith('}')
c=c[:-1]+block+'  }\n}\n'
new=call(P+'/rulesets',{'source':{'files':[{'name':f['name'],'content':c}]}})['name']
call(P+'/releases/cloud.firestore',{'release':{'name':rel['name'],'rulesetName':new}},'PATCH')
print('::notice::deployed '+new+' previous '+rel['rulesetName'])
