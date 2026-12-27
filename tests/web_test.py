# Web katmanı testi: pip install playwright && python tests/web_test.py
from pathlib import Path
from playwright.sync_api import sync_playwright
URL=(Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').as_uri()
with sync_playwright() as p:
    g=p.chromium.launch().new_page(viewport={'width':360,'height':700});errors=[]
    g.on('pageerror',lambda e:errors.append(str(e)));g.on('dialog',lambda d:d.accept());g.goto(URL)
    n=lambda:g.evaluate('S.cvs.length')
    g.evaluate('sample()');g.evaluate('addCv({...D()})');assert n()==2
    g.evaluate('delCv()');assert n()==1 and g.evaluate('D().name')
    g.evaluate("loadBackup(JSON.stringify({cvs:[{name:'A'},null,{name:'B',img:'bad'}],p:9}))")
    assert n()==3 and g.evaluate('S.p==0 && !S.cvs[2].img')
    g.locator('summary').nth(2).click();g.wait_for_timeout(100);g.evaluate('form()');assert g.locator('details[open]').count()==2
    for i in (1,2): g.evaluate(f'tab({i})')
    g.evaluate('setDoc(1);draft()');assert 'A' in g.inner_text('#cv')
    g.reload();assert n()==3
    # Kapalı test hataları: kaydet ve reklam butonları her ekranda görünür kalmalı
    assert 'inset:' not in g.content(), 'inset eski WebView surumlerinde yok'
    def visible(sel):
        b=g.locator(sel).bounding_box(); v=g.viewport_size
        assert b and b['y']>=0 and b['y']+b['height']<=v['height'] and b['x']>=0 and b['x']+b['width']<=v['width']+1,(sel,v,b)
    for w,h in ((320,480),(360,640),(412,915),(640,320),(800,1280)):
        g.set_viewport_size({'width':w,'height':h})
        for d in (0,1):
            g.evaluate(f'tab(2);setDoc({d})'); visible('#pdfb')
            g.evaluate('scrollTo(0,document.body.scrollHeight)'); visible('#pdfb')
        g.evaluate('setDoc(0);tab(1);pick(4)'); visible('#pw button >> nth=0'); g.evaluate('hide()')
    # Premium temalar: kilit korunur, galeride gerçek önizleme, uzun CV'de sayfa işaretleri yerinde
    g.set_viewport_size({'width':360,'height':700})
    assert g.evaluate('T.map((_,i)=>i).filter(i=>!isOpen(i)).join()')=='1,3,4,5,6,7,8,9,10,11,12,13,14'
    g.evaluate('tab(1)'); assert g.locator('#th .tm').count()==13
    g.evaluate("S.cvs=[{name:'Ayşe Yılmaz',exp:Array(12).fill('Uzman|Şirket|2020\\nAçıklama %20\\nİkinci madde').join('\\n\\n'),skill:Array.from({length:40},(_,i)=>'Beceri '+i).join(', ')}];S.p=0")
    for i in (1,3,4,5,6,7,8,9,10,11,12,13,14):
        g.evaluate(f'open[{i}]=9e15;S.th={i};tab(2)'); g.wait_for_timeout(150)
        assert g.evaluate("[...document.querySelectorAll('#cv .rh')].length>0 && [...document.querySelectorAll('#cv .rh,#cv .pb')].every(x=>getComputedStyle(x).position=='absolute')"),i
        assert g.evaluate("(()=>{const c=document.querySelector('#cv .cv'),o=c.getBoundingClientRect();return[...c.querySelectorAll('h1,h2,li,p,b')].every(x=>{const r=x.getBoundingClientRect();return !r.width||(r.left>=o.left-1&&r.right<=o.right+1)})})()"),('tasma',i)
    assert not errors,errors
    print('OK')
