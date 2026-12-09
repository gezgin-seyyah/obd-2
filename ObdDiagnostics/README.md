# OBD Diagnostics - Android Uygulamasi

Piyasadaki standart ELM327/STN11xx tabanli OBD-II Bluetooth/Wi-Fi
adaptorlerine (ucuz jenerik klonlardan OBDLink/BlueDriver gibi markali
cihazlara kadar) baglanan, arac arizalarini okuyup internetten arayan,
tum desteklenen sensorleri canli izleyen ve guvenlik kilidi olmayan
kodlama kanallarini acan bir Kotlin + Jetpack Compose Android projesi.

## Kapsam disinda birakilanlar (bilerek)

Bu proje su islevleri **icermez** ve icermeyecek sekilde tasarlandi:

- **Anahtar/immobilizer PIN kodu okuma veya anahtar programlama.** Bu,
  aracin calinma onleme sisteminin kendisi; bunu yapan bir arac, sahiplik
  dogrulamasi olmadan ayni sekilde kotuye kullanilabilir.
- **Xhorse, Autel IM608 gibi profesyonel anahtar/immobilizer cihazlari.**
  Bu cihazlarin temel islevi yukaridaki maddeyle ayni kategoriye giriyor.
- **Guvenlik erisimi (seed/key) ile kilitli kodlama parametreleri.**
  Sadece ureticinin bilerek acik biraktigi, servis/bayi seviyesindeki
  "long coding" kanallari desteklenir (VCDS/OBDeleven/Carly'nin yaptigi
  sinifta).
- **Emisyon kontrol sistemlerini (DPF/EGR/MIL) devre disi birakan veya
  kilometre sayacini degistiren kodlamalar.** Bunlar "defeat device"
  sayilip yasal sorun yaratabiliyor; sisteme dahil edilmedi.

## Kodlama nasil kalici oluyor? (OBD soker misiniz, sokmez misiniz?)

Bu uygulamanin kodlama modeli **"gecici baglan, kalici yaz"** seklindedir -
VCDS/OP-COM/Carly'nin calisma bicimiyle ayni:

1. OBD adaptoru telefona/araca **gecici olarak** baglanir.
2. Uygulama yeni ayari `WriteDataByIdentifier` (UDS) ile ECU'ya yazar.
3. Deger **ECU'nun kendi flas/EEPROM hafizasina kalici olarak kaydedilir.**
4. Adaptor **cikarilabilir** - ayar aracin kendi beynine zaten yazildigi
   icin oyle kalir, OBD portu normal kullanima doner.

Bu, bazi satici/kullanicilarin (orn. Astra H icin ozel donanim ureten
Yasin Sucu'nun "OBD Ek Ozellik ve Guvenlik Modulu") yaptigi isten **farkli
bir kategoridir**: o tur urunler genelde ECU'da hic var olmayan, fabrika
dışı davranislar uretir (orn. kontak acilisinda ibre selamlama animasyonu,
km sayacinda motor suyu sicakligi gosterme, ozel flasor mantigi). Bunlar
yazilabilir bir "ayar biti" olmadigi icin CAN hattina **surekli oturan**
bir donanimla gercek zamanli uretilmek zorundadir - bu yuzden o tur
cihazlar sokulemez, surekli takili kalmasi gerekir. Bu proje o kategoriye
girmiyor: sadece ECU'da zaten var olan, belgeli "variant coding"/"long
coding" ayarlarini acip kapatiyor.

## Sorun olursa otomatik geri alma (tum araclar icin ortak)

"Bu kodlama sorun cikarir mi?" sorusunu ONCEDEN tahmin eden bir sistem
kurulamaz - bunun icin her aracin/modulun hangi degerin dogru oldugunu
bilen, dogrulanmis bir referans veritabani gerekir, bu projede boyle bir
veri yok (ve byle bir veritabani olmadan "dogru deger" uydurmak tehlikeli
olurdu). Bunun yerine, somut ve gercekten calisan bir guvenlik agi
kuruldu - `coding/SafeCodingWriter.kt` ve `coding/CodingBackupStore.kt`:

1. **Yazmadan ONCE**: degistirilecek DID'in mevcut degeri okunur ve bir
   JSON veri dosyasina (`coding_backups.json`, uygulamanin kendi dahili
   depolamasinda) kaydedilir.
2. **Yazma sonrasi kontrol**: ECU'nun yaniti kontrol edilir - herhangi bir
   UDS negatif yaniti (guvenlik erisimi dahil) "sorun" sayilir; ayrica
   yazilan deger geri okunup dogrulanir.
3. **Sorun varsa**: uygulama OTOMATIK OLARAK 1. adimda kaydedilen eski
   degeri geri yazar ve kullaniciya ne oldugunu bildirir.
4. **Manuel geri alma**: Kodlama ekraninda "Yedekler" bolumu, bu arac
   (VIN) icin kayitli tum onceki degerleri listeler; herhangi birini
   istediginiz an "Geri Yukle" ile tekrar yazabilirsiniz.

Bu katman **markadan bagimsizdir** - `SafeCodingWriter`, `VagCodingProfile`
ve `OpelCodingProfile` tarafindan ORTAK kullanilir, yani yeni bir marka
eklendiginde (bkz. "Yeni bir marka eklemek icin" asagida) ayni yedekleme/
otomatik-geri-alma davranisini otomatik olarak miras alir - markaya ozel
tekrar kod yazmaya gerek yoktur.

**Durust sinir**: bu sistem ECU'nun protokol seviyesinde bildirdigi
sorunlari (negatif yanit, dogrulama uyusmazligi) yakalar. Donanimla
uyumsuz ama protokol seviyesinde "gecerli" gorunen bir deger (orn. olmayan
bir sensor icin "var" kodlamasi) icin ECU cogu zaman hemen hata vermez -
bu daha sonra bir ariza kodu (DTC) olarak ortaya cikar. Bu yuzden bir
kodlama sonrasi Arizalar ekranini kontrol etmek iyi bir aliskanliktir;
sorun varsa "Yedekler" bolumunden eski degere donebilirsiniz.

## Baglanti ve kodlama gecmisi (Car Scanner tarzi)

`history/HistoryStore.kt`, her OBD baglantisini bir "oturum" olarak kaydeder
(`diagnostic_history.json`, uygulamanin dahili depolamasinda):

- **Baglanti ANINDA**: arac arizalari (DTC) otomatik okunur ve kaydedilir.
- **Baglanti KAPANIRKEN**: arizalar tekrar okunur, "sonrasi" olarak kaydedilir
  - boylece bir baglanti oturumunun basinda/sonunda ne degisti gorulebilir.
- O oturumda yapilan **her kodlama islemi** (onceki deger, yeni deger, sonuc:
  basarili/geri-alindi/manuel-geri-yukleme) ayri kayitlar olarak tutulur.
- Gecmis Ekrani (`ui/HistoryScreen.kt`), DTC ekranindaki "Gecmis" butonundan
  acilir; Car Scanner'daki gibi gecmis oturumlari tarih sirasiyla listeler.

**Onemli - bu, kodlama yedekleme sistemini ETKILEMEZ:** `HistoryStore`,
`coding/CodingBackupStore.kt`'den tamamen AYRI bir dosyadir ve farkli bir
amaca hizmet eder - CodingBackupStore "geri yukleme" icin SADECE en son
degeri tutar, HistoryStore ise tum gecmisi "best effort" (basarisiz olursa
sessizce yutulan) bir sekilde kaydeder. `SafeCodingWriter` icinde gecmis
kaydi adimi, yedekleme/yazma/dogrulama/geri-alma islemleri TAMAMEN
BITTIKTEN SONRA, ayri bir adim olarak calisir - yani gecmis kaydi basarisiz
olsa bile kodlama islemi veya otomatik geri-alma hic etkilenmez.

## Mimari

```
app/src/main/java/com/obddiag/app/
  connection/   Bluetooth (SPP) + Wi-Fi (TCP) tasima katmani, ELM327 AT
                komut protokolu, baglanti durumu yonetimi
  dtc/          Mode 03/04/07/0A ile ariza kodu okuma/silme, yerel
                veritabani + internetten arama
  livedata/     Desteklenen Mode 01 PID'lerini tarama + canli okuma
  coding/       Guvenlik-kilitsiz kodlama cercevesi + VAG ornek profili
  ui/           Jetpack Compose ekranlari (Baglan, Arizalar, Canli Veri,
                Kodlama)
```

### Baglanti katmani neden "evrensel"?

Piyasadaki OBD-II Bluetooth/Wi-Fi adaptorlerinin ezici cogunlugu (marka
ne olursa olsun) ayni iki seyi paylasir: standart Bluetooth **SPP**
(Serial Port Profile) soketi veya bir TCP soketi, ve ayni **ELM327 AT
komut dili**. `ElmProtocol.kt` bu komut setini konusur, bu yuzden hangi
markanin kutusuna yazdigindan bagimsiz olarak calisir. `ATI`/`STI` ile
cihaz kimligi okunup ELM327 mi yoksa STN11xx (daha yetenekli) mi
oldugu anlasilir.

### Ariza kodlari neden kismen yerel, kismen internet?

`assets/dtc_codes.json` en yaygin ~50 jenerik (P0xxx) kodu Turkce
aciklamasiyla birlikte paketler - aninda, cevrimdisi sonuc verir. Bu
listede olmayan her kod (markaya ozel P1xxx kodlari dahil) icin uygulama
tek dokunusla tarayici acip arama sorgusu olusturur (`DtcLookupHelper`).
Liste genisletilebilir: `dtc_codes.json`'a yeni kod eklemek yeterli.

### Kodlama modulu neden "sablon"?

VAG grubu (VW/Audi/Seat/Skoda) en iyi belgelenmis kodlama ekosistemidir,
bu yuzden ornek olarak secildi. Ancak **hangi bayt/bit'in hangi islevi
kontrol ettigi modul parca numarasina ve bazen model yilina gore
degisir** - bu yuzden `VagCodingProfile.kt` icindeki adresler ve DID
degerleri birer **yer tutucu**. Gercek bir aracta kullanmadan once, o tam
ECU icin dogrulanmis degerlerle (aracin servis dokumantasyonu veya
guvenilir topluluk kaynaklari) degistirilmeleri gerekiyor. Yanlis bir
deger yazmak ilgisiz bir fonksiyonu bozabilir; bu yuzden sahte/varsayilan
degerler "doğru" gibi sunulmadi.

### Opel/Vauxhall (Astra-H / Zafira-B) profili - dogru ayrim "modul" degil, "guvenlik erisimi"

`OpelCodingProfile.kt`, Astra-H'in resmi servis kilavuzlarinda B-033..B-041
olarak numaralanmis "Code Index" prosedurleriyle (ECC/SAC, IPC, REC, Radio,
DIS gibi modullerde) ayni kategoriyi hedefler - OP-COM'un yaptigi, fabrika/
bayi seviyesinde belgeli "variant coding" islemleri.

**Onemli duzeltme:** Ilk tasarimda "CIM modulune hic dokunma" kurali vardi,
cunku Astra-H/Zafira-B'de immobilizer CIM (Column Integration Module)
uzerinde calisiyor. Ama bu yanlis bir ayrimdi - CIM'in konfor kodlamasi
(orn. kilitlerken korna ile onay vermesi) OP-COM'un B-0xx Code Index
kategorisiyle ayni siniftadir ve normalde guvenlik erisimi istemez; sadece
CIM'in "yeni modul/immobilizer eslestirme" ekrani (ayri, "Security Code"
isteyen bir prosedur) kapsam disinda kalmali. Dogru ayrim modul degil,
**ECU'nun yazma anindaki yaniti**dir.

Bu yuzden profil artik CIM'e de dokunuyor (orn. "Kilitlerken korna ile
onay" ozelligi), ama her yazmadan sonra ECU'nun yanitini kontrol ediyor
(`UdsResponse.kt`): ECU "guvenlik erisimi gerekiyor" (NRC 0x33) derse,
uygulama bu kilidi asmaya CALISMADAN islemi durdurup kullaniciya acikca
bildiriyor (`SecurityAccessRequiredException`). Yani "guvenlik kilidi yok"
iddiasi onceden varsayilmiyor, calisma zamaninda dogrulanıyor - VAG profili
de ayni kontrolu kullanir.

Buradaki adres/DID/kod-indeksi degerleri VAG profilindeki gibi **yer
tutucu** - gercek araca yazmadan once OP-COM'un ilgili modul icin
kullandigi dogrulanmis degerle eslestirilmelidir.

### Kodlama aracin ECU'suna zarar verir mi?

Kisa cevap: dogru kullanildiginda (gercek, OP-COM'un listeledigi degerlerle)
hayir; yanlis/dogrulanmamis bir degerle denendiginde en kotu ihtimalle
**gecici bir arizaya** yol acar, kalici donanim hasari degil. Nedeni:

- `WriteDataByIdentifier` (UDS servis 0x2E), ECU'nun **tek, sinirli bir
  parametresini** hedefler - rastgele bellek adresine yazmaz. Bu yuzden
  yanlis bir deger, o DID'in temsil ettigi ozelligi (orn. yanlis dil/birim
  secimi, var olmayan bir donanim icin "acik" bir ayar) bozabilir, ama
  motor/fren/hava yastigi gibi baska bir sistemi degistiremez.
- ECU'nun kendi firmware'i (calisma yazilimi) bu islemle degismez - sadece
  konfigurasyon/varyant verisi degisir. Bu yuzden "tugla olma" (bricking)
  riski, chip-off programlama (Xprog gibi donanim seviyesi araclarla
  EEPROM'u dogrudan yeniden yazmak) ile kiyaslanamayacak kadar dusuktur.
- Gercek risk, yanlis kod-indeksi degerinin aracin fiziksel donanimiyla
  uyusmamasi (orn. olmayan bir sensor icin "var" kodlamasi) - bu genelde
  bir ariza kodu (DTC) olusturur, DTC ekranindan temizlenebilir veya
  deger geri alinarak duzeltilebilir.
- Asil dikkat edilmesi gereken an, **yazma islemi sirasinda** - Bluetooth
  baglantisi kopar veya arac aku voltaji dususe duserse (kontak kapali
  degil, motor calisir haldeyken kodlama yapmak onerilir), yarim kalan
  bir yazma ECU'yu beklenmeyen bir duruma sokabilir. Bu yuzden: (1) motor
  calisirken kodlama yapin, (2) kodlamadan once mevcut degeri okuyup not
  edin ki bir sorun olursa eski degere geri donebilesiniz.
- Guvenlik erisimi (seed/key) isteyen parametreler zaten bu uygulama
  tarafindan islenmiyor (yukaridaki NRC 0x33 kontrolu) - yani uygulamanin
  basariyla tamamladigi her yazma, zaten aracin kendi ureticisinin
  "bu, ek guvenlik onlemi gerektirmeyen bir ayar" dedigi turden bir islemdir.

Yeni bir marka eklemek icin: `CodingProfile` arayuzunu uygulayan yeni bir
sinif yazip `CodingManager.kt` icindeki listeye ekleyin.

## APK'yi GitHub uzerinden otomatik derletme

Bu ortamda APK derleyemiyorum (Google'in Android derleme sunucularina ag
erisimim yok), ama GitHub'in kendi sunuculari (GitHub Actions) bunu
yapabiliyor - `.github/workflows/build-apk.yml` dosyasi tam bunun icin:

1. GitHub'da yeni bir repo acin (public veya private, farketmez).
2. Bu klasorun TUMUNU (gizli `.github` klasoru dahil!) o repoya yukleyin -
   ya `git push` ile, ya da GitHub'in web arayuzundeki "Add file → Upload
   files" ile (ama bu yontem gizli klasorleri bazen atlayabiliyor, `git`
   kullanmak daha guvenilir).
3. GitHub'da repo sayfasinda **Actions** sekmesine gidin - "APK Olustur"
   is akisi otomatik baslamis olmali (push sonrasi), baslamadiysa
   "Run workflow" butonuyla elle tetikleyin.
4. Yesil tik gorununce (birkac dakika surer) o calistirmaya tiklayin,
   en altta **Artifacts** bolumunde "obd-diagnostics-debug-apk" dosyasini
   indirin - icinden cikan `app-debug.apk` telefonunuza kurulabilir
   (Ayarlar'dan "bilinmeyen kaynaklardan yukleme"yi acmaniz gerekebilir).

Daha once denediginizde basarisiz olmasinin olasi nedeni: projede gercek
bir `gradlew` betigi/jar dosyasi yoktu, sadece ayar dosyasi vardi - yani
`./gradlew` calistirmaya calisan herhangi bir otomatik surec direkt hata
veriyordu. Yukaridaki is akisi `gradlew`e hic ihtiyac duymuyor, Gradle'i
doğrudan GitHub'in sunucusuna kuruyor - bu sorunu ortadan kaldiriyor.

## Kurulum

1. Android Studio'da projeyi acin (bu klasorun kendisini acin).
2. Gradle senkronizasyonunu bekleyin (internet erisimi gerekir - bu
   ortamda derleme yapilmadi, kaynak kodu Android Studio'da acilmak
   uzere hazirlandi).
3. `minSdk = 26` (Android 8.0+), gercek bir cihazda test edin (Bluetooth
   SPP emulator'de calismaz).
4. Ilk calistirmada Bluetooth izinlerini onaylayin, OBD adaptorunuzu
   telefonun Bluetooth ayarlarindan onceden eslestirin, uygulamada
   listeden secip baglanin.

## Genisletme fikirleri

- `PidCatalog.kt`'a O2 sensoru banklari, yakit trimleri, EGR PID'leri
  gibi daha fazla SAE J1979 PID'i eklemek.
- `dtc_codes.json`'i genisletmek veya CSV/JSON tabanli daha kapsamli bir
  acik kaynak DTC veritabaniyla degistirmek.
- Canli veri ekranina grafik (zaman serisi) eklemek.
- Baska markalar icin `CodingProfile` uygulamalari eklemek (her biri
  icin dogrulanmis adres/DID tablosuyla).
