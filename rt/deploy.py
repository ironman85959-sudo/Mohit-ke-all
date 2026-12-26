exec(open('rt/get.py').read().split("r=get(")[0])
def send(p,b,m): return json.load(U.urlopen(U.Request('https://firebaserules.googleapis.com/v1/'+p,json.dumps(b).encode(),{'Authorization':'Bearer '+os.environ['TOKEN'],'Content-Type':'application/json'},method=m)))
P='projects/filtrom-dd311'
rel=get(P+'/releases/cloud.firestore')
new=send(P+'/rulesets',{'source':{'files':[{'name':'firestore.rules','content':open('rt/live.rules').read()}]}},'POST')['name']
send(P+'/releases/cloud.firestore',{'release':{'name':rel['name'],'rulesetName':new}},'PATCH')
print('::notice::deployed, previous '+rel['rulesetName'])
