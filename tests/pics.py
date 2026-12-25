import json,subprocess,concurrent.futures
d=json.load(open('../assets/seed.json'));l=[]
for name in d['order'][:4]:
 ids=d['rows'][name]
 for k in [id for id in ids if id in d["products"]][:10]:
  if k not in d['products']:continue
  v=d['products'][k];l.append(('https:'+v['Image_Tile']['URL'],320))
  for a in d["art"].get(k,[]):
   purpose=a["imagePurpose"]
   if purpose==2 or (name==d["order"][0] and (purpose==10 or (purpose==8 and k==ids[0]))):
    l.append((a["uri"],{2:320,8:1280,10:480}[purpose]))
for key in ['BT5P2X999VH2','9N8PMW7QMD3D']:
 for a in d['art'].get(key,[]):
  if a["imagePurpose"] in (2,8):l.append((a["uri"],320 if a["imagePurpose"]==2 else 1280))
import re
h=open("detail").read(); qs=json.loads(max(re.findall("<script[^>]*>(.*?)</script>",h,re.S),key=len))["json"]["queries"];g=next(q["state"]["data"] for q in qs if isinstance(q["state"].get("data"),dict) and q["state"]["data"].get("Screenshots"))
for a in g['Screenshots'][:5]:l.append(('https:'+a['URL'],480))
def load(i):
 url,size=l[i];subprocess.run(['curl','-fsSL','--retry','1',url+'?w='+str(size)+'&q=85&format=jpg','-o','pics/'+str(i)+'.jpg'])
json.dump(l,open('pics/list.json','w'))
with concurrent.futures.ThreadPoolExecutor(8) as p:list(p.map(load,range(len(l))))

avatars=json.load(open('../assets/gamerpics.json'))['gamerpics']
def avatar(i):
 subprocess.run(['curl','-fsSL','--retry','1',avatars[i]['thumbnailUrl'],'-o','pics/avatar'+str(i)+'.png'])
with concurrent.futures.ThreadPoolExecutor(6) as p:list(p.map(avatar,range(28)))
