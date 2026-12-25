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
    assert not errors,errors
    print('OK')
