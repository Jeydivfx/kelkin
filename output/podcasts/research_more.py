import urllib.request, urllib.parse, json, concurrent.futures, pathlib
names=['ترسناک','iranika','رادیو نیمه شب ترسناک','محاکات فلسفه هنر','ال کست','فیکشن','آخرین شاهد','نوار زرد','ردپا','کرایم تایم','بوم','لوگوس','خرمکست','محاکات','پادکست شک','ساعت صفر','ایرانیکا','رادیو نیمه شب','مانیاک','بعد صفر','فوتبال لب','ورزشگاه فوتبال','اوتسایدرز','پسینگ شات','فیت کست']
def fetch(name):
    url='https://itunes.apple.com/search?'+urllib.parse.urlencode({'term':name,'media':'podcast','entity':'podcast','limit':10,'country':'US'})
    try:
        with urllib.request.urlopen(url,timeout=30) as r: data=json.load(r)
        return name,[{k:v for k,v in p.items() if k in ['collectionName','artistName','feedUrl','artworkUrl600','collectionViewUrl']} for p in data['results']]
    except Exception as e:return name,{'error':str(e)}
with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool: results=dict(pool.map(fetch,names))
pathlib.Path('output/podcasts/search-more.json').write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding='utf-8')
print("saved")

