# TakbirPay AutoVerify - Multi Webhook (v1.1)

Ekta app theke unlimited website e payment SMS forward kora jay.

## Ki change hoyeche
- Prottek website er alada **Name + Webhook URL + Secret + Enabled switch**
- `+ Add website` button diye unlimited website add (kono limit nai)
- Prottek website e alada **Test** ebong **Delete** button, ar ekta **Test all websites** button
- SMS ashle shob enabled website e **ekshathe (parallel)** pathay
- Kono ekta website fail korle shudhu **sei website er** retry queue hoy; baki gulo prabhabito hoy na
- Prottek site ke alada secret deya jay (X-PMG-Secret header e sei site er secret jay)
- Purono version (single URL) theke update korle puran URL/Secret auto "Site 1" hishebe migrate hoye jabe
- Log e `[Site Name] HTTP 200` formate dekhay

## Server side
Kono change lagbe na. Prottek website er plugin/endpoint age jemon chilo temon e. Shudhu
oi website er URL ar secret app e add korte hobe.

## Build
GitHub e push korle `.github/workflows/build.yml` automatic APK build korbe
(Actions -> Build APK -> TakbirPay-AutoVerify-APK artifact).
