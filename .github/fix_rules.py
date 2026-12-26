import json,os,urllib.request as U
API='https://firebaserules.googleapis.com/v1/';P='projects/filtrom-dd311'
def call(path,body=None,method=None):
    r=U.Request(API+path,json.dumps(body).encode() if body else None,{'Authorization':'Bearer '+os.environ['TOKEN'],'Content-Type':'application/json'},method=method)
    try: return json.load(U.urlopen(r))
    except U.HTTPError as e:
        print('::error::'+path.split('/')[-1]+' '+str(e.code)+' '+e.read().decode()[:600].replace('\n',' ')); raise
rel=call(P+'/releases/cloud.firestore')
src=call(rel['rulesetName'])['source']['files']
c=src[0]['content']
old="allow update: if live() && (u == request.auth.uid || admin()"
if len(src)!=1 or c.count(old)!=1: print('::error::pattern count '+str(c.count(old)))
assert len(src)==1 and c.count(old)==1
c=c.replace(old,"allow update: if live() && ((u == request.auth.uid && selfSafe()) || admin()")
helper='''function selfSafe() {
    let n = request.resource.data;
    let o = resource.data;
    return n.get('verified', false) == o.get('verified', false)
      && (n.get('suspended', false) == o.get('suspended', false) || n.get('suspended', false) == true)
      && n.get('strikes', 0) >= o.get('strikes', 0)
      && (!keys().hasAny(['strikeAt']) || n.get('strikes', 0) > o.get('strikes', 0));
  }

  // ---------- users ----------'''
c=c.replace('// ---------- users ----------',helper,1)
files=[{'name':src[0]['name'],'content':c}]
def case(expect,before,after):
    return {'expectation':expect,'request':{'auth':{'uid':'a','token':{'email_verified':True,'email':'t@x.com','firebase':{'sign_in_provider':'google.com'}}},'path':'/databases/(default)/documents/users/a','method':'update','resource':{'data':after}},'resource':{'data':before}}
tests=[case('ALLOW',{'name':'x'},{'name':'y'}),
 case('ALLOW',{'strikes':2},{'strikes':3,'suspended':True}),
 case('DENY',{'suspended':True},{'suspended':False}),
 case('DENY',{'strikes':2},{'strikes':0}),
 case('DENY',{'name':'x'},{'name':'x','verified':True})]
res=call(P+':test',{'source':{'files':files},'testSuite':{'testCases':tests}})
states=[t['state'] for t in res.get('testResults',[])]
print(states,res.get('issues'))
if states!=['SUCCESS']*len(tests): print('::error::tests '+str(states)+' '+json.dumps(res)[:900])
assert states==['SUCCESS']*len(tests)
new=call(P+'/rulesets',{'source':{'files':files}})['name']
call(P+'/releases/cloud.firestore',{'release':{'name':rel['name'],'rulesetName':new}},'PATCH')
print('deployed; previous',rel['rulesetName'])
