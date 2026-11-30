# ⚡ InfoLight

Android-застосунок і віджети: повітряна тривога (область/район), графіки відключень світла (ДТЕК та інші обленерго), погода, EcoFlow.

## Можливості
- Віджети: **Повний 4×2**, **Смуга з графіком 4×1**, **Рядок 4×1**, **Міні 2×2**; 7 тем
- Ковзна смуга графіка (−2 год … +22 год), щойно опубліковано графік на завтра
- Сповіщення: тривога/відбій, за 30 хв до відключення, зміна графіка, низький заряд EcoFlow
- Тривога по району — з власним токеном alerts.in.ua; без токена — по області (ubilling.net.ua)

## Збірка
Автоматично: GitHub Actions → вкладка **Actions** → останній запуск → артефакт `InfoLight`.

Для підпису тим самим ключем додайте у *Settings → Secrets and variables → Actions*:
- `KEYSTORE_B64` — файл `release.jks` у base64 (`base64 -w0 release.jks`)
- `KEYSTORE_PASSWORD` — пароль ключа

Локально (Ubuntu): `sudo apt install android-sdk-platform-23 aapt dalvik-exchange apksigner zipalign`, потім
`KS_PASS=... bash build.sh`.

## Джерела даних
alerts.in.ua, ubilling.net.ua, svitlo.live (неофіційний проксі графіків ДТЕК), open-meteo.com, EcoFlow Developer API.
Неофіційний застосунок, не повʼязаний з ДТЕК чи державними службами.
