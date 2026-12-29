# Natalic

Emulador de Nintendo DS para Android. Em prova técnica.

O app não inclui jogos nem BIOS. Use somente cópias dos seus próprios cartuchos ou homebrew.

## Compilar

Requer JDK 17 e o Android SDK 36.

```sh
./gradlew assembleDebug
```

O app não traz jogos. Adicione seus arquivos `.nds` pelo botão de mais.

## Componentes de terceiros

| Componente | Origem | Licença |
| --- | --- | --- |
| LibretroDroid | commit `ff29deb257` com o patch de `terceiros/libretrodroid`, que também refaz o `.aar` | GPL-3.0 |
| melonDS DS | buildbot do libretro, binários de 2026-12-28 (arm64-v8a) e 2026-12-29 (x86_64) | GPL-3.0 |
| Skins oficiais do Manic EMU | github.com/Manic-EMU/ManicEMUSkins, commit `63c04f92` | CC BY 4.0 |
| Figtree | github.com/erikdkennedy/figtree | OFL 1.1 |
| Lucide | lucide.dev | ISC |
| Motmotmotus 1.03 (nos testes e na imagem das prévias de skin) | github.com/cr0issant/Motmotmotus | GPL-3.0 |

SHA-256 dos cores em `app/src/main/jniLibs`:

- arm64-v8a: `9915df9386e7dec21ef1a9584e56d1fb1386ff60e5cc3b5ea411b5926a02d8a0`
- x86_64: `bcac4ee630ff57a271987c4f20ee6d2b565813e58a69d140c28dd7487e6cf97a`

Antes de distribuir o app, estes binários devem ser trocados por um build próprio a partir da
tag 1.4.0 do melonDS DS, para que o código-fonte correspondente seja conhecido.

## Licença

GPL-3.0. Veja [LICENSE](LICENSE).
