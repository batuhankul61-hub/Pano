#!/usr/bin/env python3
"""Pano klavyesinin kelime listesini üretir (app/src/main/assets/klavye/kelimeler.txt).

Kullanım: python3 -I scripts/klavye-kelimeleri.py tr_full.txt app/src/main/assets/klavye/kelimeler.txt

Kaynak: https://github.com/hermitdave/FrequencyWords (content/2018/tr/tr_full.txt, OpenSubtitles 2018),
CC BY-SA 4.0. Üretilen liste de aynı lisansladır.

klavye-ayikla.txt: macOS'un Türkçe yazım denetiminin tanımadığı kelimeler. Küçük harfle yazılan atılır; büyük harfle
başlayan (çoğu yabancı) özel addır, büyük harfle ve geriden önerilir.

Çıktı: her satırda "kelime puan" (puan = 10 × ln(sayı)). Satırlar Türkçe harfleri sadeleştirilmiş
(ç→c, ı→i...) yazıma göre sıralıdır; uygulama ikili aramayla arar, sıra bozulmamalı.
"""
import collections
import math
import re
import sys
from pathlib import Path

LETTERS = set("abcçdefgğhıijklmnoöpqrsştuüvwxyzâîû")
FOLD = str.maketrans("çğıöşüâîû", "cgiosuaiu")
MIN_COUNT = 100
KEEP_SHORT = 3000   # iki harfliler: yalnızca gerçekten sık olanlar
PLAIN_RATIO = 30    # "icin" gibi Türkçe harfsiz yazım, doğrusu bu kadar kat sıksa atılır

# Öneri olarak çıkmasın. "$" kelime sonu.
BLOCKED = re.compile(
    r"^(siki[mşyn]|sike|sikt|sikl|sikil|siki$|sik$|sikte|sokuk|amına|amını|amcı|amcık|orospu|oruspu|piç|yarra[kğ]|"
    r"göt$|götü[mn]?$|götün[üe]|göte$|götveren|kahpe|kaltak|fahişe|ibne|puşt|taşa[kğ]|gavat|pezeven|yavşa[kğ]|sürtü[kğ]|"
    r"dalyara|am$|fuck|shit|bitch|zenci|nigg)"
)

# Altyazılarda az geçen ama araçta çok aranan adlar. Ortak anlamı olan (ordu, van, deniz...) küçük yazılır.
NAMES = """
Adana Adıyaman Afyon Afyonkarahisar ağrı Aksaray Amasya Ankara Antalya Ardahan Artvin Aydın Balıkesir Bartın batman Bayburt
Bilecik Bingöl Bitlis Bolu Burdur Bursa Çanakkale Çankırı Çorum Denizli Diyarbakır Düzce Edirne Elazığ Erzincan Erzurum
Eskişehir Gaziantep Giresun Gümüşhane Hakkari Hatay Iğdır Isparta İstanbul İzmir Kahramanmaraş Karabük Karaman Kars Kastamonu
Kayseri Kilis Kırıkkale Kırklareli Kırşehir Kocaeli Konya Kütahya Malatya Manisa Mardin Mersin Muğla muş Nevşehir Niğde ordu
Osmaniye Rize Sakarya Samsun Şanlıurfa Urfa Siirt Sinop Sivas Şırnak Tekirdağ tokat Trabzon Tunceli uşak van Yalova Yozgat Zonguldak
Kadıköy Üsküdar Beşiktaş Şişli Taksim Beyoğlu Bakırköy Ataşehir Ümraniye Maltepe kartal Pendik Tuzla Beylikdüzü Esenyurt Avcılar
Başakşehir Sarıyer levent Maslak Mecidiyeköy Çekmeköy Sancaktepe Beykoz Eminönü Sultanahmet Bostancı Kozyatağı Göztepe Fatih Eyüp
Çankaya Kızılay Keçiören Yenimahalle Etimesgut Bornova Karşıyaka konak Alsancak Çeşme Bodrum Marmaris Fethiye Alanya Kemal Kuşadası
Gebze İzmit İnegöl Nilüfer Osmangazi yıldırım Göreme Kapadokya Uludağ Sapanca Şile Ağva kaş kalkan Datça Ayvalık Assos Türkiye
Tarkan Sezen Aksu Müslüm Gürses İbrahim Tatlıses Ferdi Tayfur Orhan Gencebay neşet Ertaş barış Manço Cem karaca Ajda Pekkan zeki Müren
sıla hadise Murat boz Kenan Doğulu Mustafa sandal Serdar Ortaç yıldız Tilbe Ebru Gündeş Bülent Ersoy duman Mabel Matiz ceza Sagopa Kajmer
Ezhel Zeynep bastık Edis Buray simge Aleyna tilki derya Uluğ Merve Özbey Melike şahin mor ötesi maNga Athena Şebnem ferah Teoman
Ahmet kaya Selda Bağcan Gripin Pinhani Madrigal Dedublüman Volkan konak Cengiz Kurtoğlu Azer bülbül Hakan Altun Funda arar Candan Erçetin
Mehmet Mustafa Ayşe Fatma Emine Hüseyin Hasan Ali Yusuf Ömer Emre Batuhan Burak Elif Zehra Hatice Kübra Esra Büşra Merve Gökhan Serkan
Atatürk cumhuriyet İnönü Migros Starbucks Shell Opet petrol Spotify YouTube Netflix WhatsApp Instagram Google Trugo Eşarj zes
""".split()
WORDS = """
navigasyon şarj istasyonu istasyon otopark benzinlik eczane hastane havalimanı havaalanı otogar restoran kafe market avm alışveriş merkezi
cadde caddesi sokak sokağı mahalle mahallesi bulvarı köprüsü sahil otoyol otel lokanta kebap köfte pide lahmacun baklava
şarkı şarkısı şarkıları türkü türküleri arabesk akustik remix canlı performans konser albüm klip karaoke
""".split()
FOREIGN_SHARE = 0.1   # yabancı özel adların sıklığı bu kadar sayılır
NAME_COUNT, WORD_COUNT = 4000, 8000


def lower(w):
    return w.replace("İ", "i").replace("I", "ı").lower().replace("i̇", "i")


def main(source, target):
    counts = collections.Counter()
    with open(source, encoding="utf8") as f:
        for line in f:
            word, n = line.rsplit(" ", 1)
            word = lower(word)
            if word and set(word) <= LETTERS:
                counts[word] += int(n)

    # Türkçe harfsiz ya da eksik harfli yazımlar, doğru yazımın yanında elenir.
    groups = collections.defaultdict(list)
    for w, n in counts.items():
        if n >= MIN_COUNT:
            groups[w.translate(FOLD)].append(w)

    def misspelled(w):
        return any(
            counts[o] > counts[w] * PLAIN_RATIO and all(a == b or a == b.translate(FOLD) for a, b in zip(w, o))
            for o in groups[w.translate(FOLD)] if o != w
        )

    out = {}
    for group in groups.values():
        for w in group:
            if len(w) < 2 or len(w) > 22 or (len(w) == 2 and counts[w] < KEEP_SHORT):
                continue
            if BLOCKED.match(w) or re.search(r"(.)\1\1|[qwx]", w) or not re.search("[aeıioöuüâîû]", w) or misspelled(w):
                continue
            out[w] = (w, counts[w])
    for w in Path(__file__).with_name("klavye-ayikla.txt").read_text(encoding="utf8").split():
        found = out.pop(lower(w), None)
        if found and w != lower(w):
            out[lower(w)] = (w, max(MIN_COUNT, found[1] * FOREIGN_SHARE))
    out["o"] = ("o", counts["o"])
    for w in WORDS:
        out[w] = (w, max(WORD_COUNT, counts[w]))
    for name in NAMES:
        out[lower(name)] = (name, max(NAME_COUNT, counts[lower(name)]))

    rows = sorted(out.values(), key=lambda r: (lower(r[0]).translate(FOLD), lower(r[0])))
    with open(target, "w", encoding="utf8", newline="\n") as f:
        f.writelines(f"{w} {round(10 * math.log(n))}\n" for w, n in rows)
    print(len(rows), "kelime")


main(*sys.argv[1:])
