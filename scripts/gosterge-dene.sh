#!/bin/zsh
# Pano'nun gösterge ekranını (ClusterActivity) sürücü göstergesinde kısa süre dener, sonra BYD göstergesini geri getirir.
# Kullanım: scripts/gosterge-dene.sh [saniye=15] [adb seri no] [izgara]
# Üçüncü değişken "izgara" ise ölçüm ızgarası çizilir (BYD katmanlarını fotoğraftan ölçmek için).
# Komutlar byd-dashcast / BYDMate belgelerinden; 26.12.2026'da Atto 2 (DiLink 3.0) üzerinde denendi.
# 29/30/31 (gösterge boyutu) ve 1 (Qt bağlantısını koparır) ASLA gönderilmez.
#
# Güvenlik sırası (26.12.2026'da bir deneme yarıda kesilince gösterge ~1 dk donuk Pano karesinde kaldı; BYD'nin kendi hızı
# o kipte gizli olduğu için sürücü sabit "19 km/sa" gördü):
# 1. Geri dönüş (18, 0) ARAÇTA zamanlanır: Mac, hotspot ya da bu betik ölse de gösterge geri gelir.
# 2. Pano ekranı göstergeye geçmeden ÖNCE açılır; açılmazsa hiç geçilmez.
# 3. Pano ekranı geri dönüşten sonra kapanır: göstergede hiçbir an donuk kare kalmaz.
SURE=${1:-15}
ADB=(adb); [[ -n "$2" ]] && ADB=(adb -s "$2")
send() { "${ADB[@]}" shell service call AutoContainer 2 i32 1000 i32 "$1" s16 '""'; }
geri() { echo "geri: BYD göstergesi"; send 18; sleep 1; send 0; }

# 1. Araç içi zamanlayıcı (nohup altında `am start` çalışmıyor ama `service call` çalışıyor).
"${ADB[@]}" shell "nohup sh -c 'sleep $((SURE + 5)); service call AutoContainer 2 i32 1000 i32 18 s16 \"\"; sleep 1; service call AutoContainer 2 i32 1000 i32 0 s16 \"\"' > /sdcard/gosterge-geri.log 2>&1 &"

# 2. Pano ekranı önce (display 1 sanal ekranı BYD kipinde de var); süresi geri dönüşten uzun.
if ! "${ADB[@]}" shell am start --display 1 -n app.pano.launcher/.cluster.ClusterActivity --ei sure $((SURE + 15)) ${3:+--ez izgara true} | grep -q "^Starting"; then
    echo "Pano ekranı açılmadı, göstergeye geçilmiyor"; exit 1
fi
sleep 3   # harita yüklensin
# Buradan sonra yarıda kesilirse de gösterge geri gelsin (araçtaki zamanlayıcı ayrıca var).
trap geri EXIT INT TERM
echo "göstergeye geçiliyor ($SURE sn)"
send 16; sleep 3
send 35
sleep "$SURE"
