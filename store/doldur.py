# Kullanım: python store/doldur.py "Ad Soyad" eposta@alanadi.com https://siten.com/privacy.html "1 Ocak 2027"
import sys, html
from pathlib import Path
if len(sys.argv)!=5: sys.exit('4 bilgi gerekli: ad, e-posta, gizlilik adresi, tarih')
root=Path(__file__).resolve().parents[1]
name,mail,url,date=sys.argv[1:]
for rel,esc in (('store/privacy.html',html.escape),('app/src/main/assets/index.html',lambda v:v.replace('\\','\\\\').replace("'","\\'"))):
    p=root/rel; s=p.read_text(encoding='utf-8')
    for key,val in (('[GELİŞTİRİCİ ADI]',name),('[E-POSTA]',mail),('[GİZLİLİK ADRESİ]',url),('[TARİH]',date)):
        s=s.replace(key,esc(val))
    p.write_text(s,encoding='utf-8')
print('Tamam')
