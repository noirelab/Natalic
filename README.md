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
| Skins oficiais do Manic EMU | github.com/Manic-EMU/ManicEMUSkins, commit `63c04f92` | CC BY 4.0 |
| Figtree | github.com/erikdkennedy/figtree | OFL 1.1 |
| Lucide | lucide.dev | ISC |
| Motmotmotus 1.03 (nos testes e na imagem das prévias de skin) | github.com/cr0issant/Motmotmotus | GPL-3.0 |

SHA-256 do core em `app/src/main/jniLibs/arm64-v8a`: `e9eb1618fb3b77c3506ea2f26cef3800c1c35e71f4f965d34cbeaa33e1d64631`

O repositório só traz o core para celulares (arm64-v8a). Para abrir jogos no emulador do Android em um PC,
coloque um `libmelondsds.so` x86_64 em `app/src/debug/jniLibs/x86_64`. A pasta é ignorada pelo git, e o arquivo
só entra na versão de debug.

## Licença

GPL-3.0. Veja [LICENSE](LICENSE).
