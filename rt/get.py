import json,os,urllib.request as U
def get(p): return json.load(U.urlopen(U.Request('https://firebaserules.googleapis.com/v1/'+p,headers={'Authorization':'Bearer '+os.environ['TOKEN']})))
r=get('projects/filtrom-dd311/releases/cloud.firestore')
open('rt/live.rules','w').write(get(r['rulesetName'])['source']['files'][0]['content'])
