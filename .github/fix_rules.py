import json,os,urllib.request as U
API='https://firebaserules.googleapis.com/v1/';P='projects/filtrom-dd311'
def call(path,body=None,method=None):
    r=U.Request(API+path,json.dumps(body).encode() if body else None,{'Authorization':'Bearer '+os.environ['TOKEN'],'Content-Type':'application/json'},method=method)
    return json.load(U.urlopen(r))
rel=call(P+'/releases/cloud.firestore')
files=call(rel['rulesetName'])['source']['files']
c=files[0]['content']
for a,b in [("'postreel': 60}","'postreel': 60, 'video': 10}"),("['checkin', 'reels5', 'game', 'postreel']","['checkin', 'reels5', 'game', 'postreel', 'video']")]:
    assert c.count(a)==1; c=c.replace(a,b)
new=call(P+'/rulesets',{'source':{'files':[{'name':files[0]['name'],'content':c}]}})['name']
call(P+'/releases/cloud.firestore',{'release':{'name':rel['name'],'rulesetName':new}},'PATCH')
print('::notice::deployed; previous '+rel['rulesetName'])
