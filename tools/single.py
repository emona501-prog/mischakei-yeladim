"""אורז את המשחק לקובץ HTML אחד. python3 tools/single.py <פלט>"""
import base64,json,re,sys,pathlib
w=pathlib.Path(__file__).resolve().parent.parent/'www'
s=(w/'index.html').read_text('utf8'); v=json.loads((w.parent/'version.json').read_text())['version']
u=lambda f,m:f'data:{m};base64,'+base64.b64encode((w/f).read_bytes()).decode()
s=re.sub(r"url\('(fonts/[^']+)'\)",lambda m:f"url('{u(m[1],'font/woff2')}')",s)
s=s.replace('href="icon.png"','href="'+u('icon.png','image/png')+'"')
s=s.replace("url:`img/${i+1}.jpg`","url:IMGS[i]").replace('const GALLERY=','const IMGS='+json.dumps([u(f'img/{i}.jpg','image/jpeg') for i in range(1,21)])+';\nconst GALLERY=')
s=s.replace("'music.mp3'","'"+u('music.mp3','audio/mpeg')+"'").replace('__APP_VERSION__',v)
assert not re.search(r"['`\"](img|fonts)/",s)
pathlib.Path(sys.argv[1]).write_text(s,'utf8')
