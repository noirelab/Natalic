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
| melonDS DS 1.4.0 (arm64-v8a) | commit `f394adba` com os patches de `terceiros/melondsds`, que levam o renderizador para OpenGL ES 3.2 | GPL-3.0 |
| melonDS DS (x86_64, só para o emulador) | buildbot do libretro, binário de 2026-12-29, sem OpenGL | GPL-3.0 |
| Skins oficiais do Manic EMU | github.com/Manic-EMU/ManicEMUSkins, commit `63c04f92` | CC BY 4.0 |
| Figtree | github.com/erikdkennedy/figtree | OFL 1.1 |
| Lucide | lucide.dev | ISC |
| Motmotmotus 1.03 (nos testes e na imagem das prévias de skin) | github.com/cr0issant/Motmotmotus | GPL-3.0 |

SHA-256 dos cores em `app/src/main/jniLibs`:

- arm64-v8a: `e9eb1618fb3b77c3506ea2f26cef3800c1c35e71f4f965d34cbeaa33e1d64631`
- x86_64: `bcac4ee630ff57a271987c4f20ee6d2b565813e58a69d140c28dd7487e6cf97a`

Antes de distribuir o app, o binário x86_64 deve sair do pacote ou ser trocado por um build próprio,
para que o código-fonte correspondente seja conhecido.

## Licença

GPL-3.0. Veja [LICENSE](LICENSE).
