# Portaria

App Android de controle de acesso: entrada e saída de pessoas e veículos, com data e hora, e relatório em PDF.

## Baixar o app

**[Baixar Portaria.apk](../../releases/latest/download/Portaria.apk)**

Abra o link no celular Android, baixe e toque no arquivo para instalar.

## Como o APK é gerado

A cada alteração na branch `main`, o GitHub Actions monta o APK com as ferramentas oficiais do Android (`.github/workflows/build-apk.yml`) e publica em *Releases*.

- `app/` – projeto Android (WebView que carrega o app de `app/src/main/assets/www`)
- `web/` – mesma versão como PWA
