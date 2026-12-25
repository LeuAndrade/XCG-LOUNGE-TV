import xml.etree.ElementTree as ET,subprocess,os,concurrent.futures
seen=set()
def get(name):
 g,a,v,t=name.split(':')
 if a=='tracing':t='aar'
 if g=='org.robolectric' and a=='junit':return []
 if a in seen:return []
 seen.add(a)
 url=('https://dl.google.com/dl/android/maven2/' if g.startswith('androidx') else 'https://repo.maven.apache.org/maven2/')+g.replace('.','/')+'/'+a+'/'+v+'/'+a+'-'+v+'.'
 def fetch(ext):
  file=a+'.'+ext
  if not os.path.exists(file):subprocess.check_call(['curl','-fsSL','--retry','2',url+ext,'-o',file])
  return file
 try:
  fetch(t)
  if t=='aar':subprocess.run('unzip -p '+a+'.aar classes.jar > '+a+'.jar',shell=True)
  if a.startswith('android-all') or a=='nativeruntime-dist-compat':return []
  e=ET.parse(fetch('pom')).getroot();out=[]
  for d in e.findall('./{*}dependencies/{*}dependency'):
   f=lambda key,df='':d.findtext('{*}'+key,df)
   if f('scope') in ['test','provided'] or f('optional')=='true':continue
   ver=f('version').strip('[]')
   if not ver or '$'in ver:continue
   out.append(':'.join([f('groupId'),f('artifactId'),ver,f('type','jar')]))
  return out
 except:print('fail',name,flush=True);return []
q=['org.robolectric:robolectric:4.14.1:jar','junit:junit:4.13.2:jar','org.robolectric:android-all-instrumented:14-robolectric-10818077-i7:jar','org.hamcrest:hamcrest-core:1.3:jar','org.ow2.asm:asm:9.7.1:jar','com.google.guava:failureaccess:1.0.2:jar']
with concurrent.futures.ThreadPoolExecutor(12) as ex:
 while q:
  q=sum(ex.map(get,q),[])
