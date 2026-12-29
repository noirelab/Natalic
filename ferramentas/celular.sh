#!/usr/bin/env bash
# Celular pelo cabo USB. Com mais de um aparelho, escolha com ANDROID_SERIAL.
#   celular.sh instalar [arquivo ...]   instala o app e copia os arquivos para Download
#   celular.sh tela                     espelha a tela no workspace 9
#   celular.sh log [segundos]           mede o jogo aberto; sem segundos, até Ctrl+C
#   celular.sh tudo [arquivo ...]       instala, espelha e mede
set -euo pipefail
raiz="$(cd "$(dirname "$0")/.." && pwd)"
pacote=io.github.noirelab.natalic

aparelho() {
    echo "Esperando o celular. Ligue a depuração USB e aceite o aviso na tela dele."
    adb wait-for-device
    echo "Conectado: $(adb shell getprop ro.product.manufacturer) $(adb shell getprop ro.product.model), Android $(adb shell getprop ro.build.version.release)"
}

instalar() {
    # -r mantém jogos e saves
    adb install -r "${APK:-$raiz/app/build/outputs/apk/debug/app-debug.apk}"
    for arquivo in "$@"; do adb push "$arquivo" /sdcard/Download/; done
    if (($#)); then adb shell content call --method scan_volume --uri content://media --arg external_primary >/dev/null || true; fi
    adb shell am start -n "$pacote/.MainActivity" >/dev/null
}

tela() {
    hyprctl eval 'hl.window_rule({ match = { class = "^(scrcpy)$" }, workspace = "9 silent" })' >/dev/null || true
    # O som continua no celular, que é onde ele precisa ser avaliado
    setsid -f scrcpy --no-audio --stay-awake --max-size 1600 --window-title "Natalic no celular" >/tmp/natalic-scrcpy.log 2>&1
    echo "Tela aberta no workspace 9."
}

log() {
    local pasta csv inicio=$SECONDS limite="${1:-0}" pid_log
    pasta="$HOME/Downloads/natalic-log-$(date +%Y%m%d-%H%M%S)"
    mkdir -p "$pasta"
    csv="$pasta/desempenho.csv"
    # Só o que é do app, sem as mensagens dos outros aplicativos
    adb logcat -T 1 -v time --uid "$(adb shell pm list packages -U "$pacote" | sed 's/.*uid://' | tr -d '\r')" >"$pasta/logcat.txt" 2>&1 &
    pid_log=$!
    trap 'kill '"$pid_log"' 2>/dev/null || true; adb shell dumpsys SurfaceFlinger --timestats -disable >/dev/null 2>&1 || true; resumo "'"$csv"'"' EXIT
    trap 'exit 0' INT TERM
    echo "segundo,fps,engasgos_pct,cpu_pct,memoria_mb,bateria_c,aquecimento" | tee "$csv"
    while ((limite == 0 || SECONDS - inicio < limite)); do
        adb shell '
            dumpsys SurfaceFlinger --timestats -clear -enable >/dev/null; sleep 5
            dumpsys SurfaceFlinger --timestats -dump
            pid=$(pidof '"$pacote"':jogo)
            echo "@cpu $([ -n "$pid" ] && top -b -n 1 -p $pid -o %CPU -q | tail -1)"
            echo "@mem $([ -n "$pid" ] && dumpsys meminfo $pid | grep -E "^ +TOTAL ")"
            echo "@bat $(dumpsys battery | grep temperature)"
            echo "@term $(dumpsys thermalservice | grep -m1 "Thermal Status")"
        ' </dev/null | tr -d '\r' | awk -v t="$((SECONDS - inicio))" '
            /^layerName/ { jogo = /SurfaceView/ && /JogoActivity/; if (jogo) lendo = 0 }
            jogo && /averageFPS/ { fps = $3 }
            # Quadros que demoraram mais de 34 ms, ou seja, perderam pelo menos um a 60 por segundo
            /histogram/ { lendo = jogo && /^present2present / ; next }
            lendo && /ms=/ { for (i = 1; i <= NF; i++) { split($i, q, "ms="); total += q[2]; if (q[1] > 34) lentos += q[2] } }
            # Memória que o Android não recupera sozinho: páginas alteradas mais as compactadas (swap). A ROM mapeada fica de fora
            /^@cpu/ { cpu = $2 } /^@mem/ { mem = ($4 + $6) / 1024 }
            /^@bat/ { bat = $NF / 10 } /^@term/ { term = $NF }
            END { printf "%d,%s,%s,%s,%s,%s,%s\n", t, fps, total ? sprintf("%.1f", 100 * lentos / total) : "", cpu, mem ? sprintf("%d", mem) : "", bat, term }
        ' | tee -a "$csv"
    done
}

resumo() {
    awk -F, 'NR > 1 && $2 != "" { n++; f += $2; if (min == "" || $2 < min) min = $2; e += $3; if ($5 > m) m = $5; if (b0 == "") b0 = $6; b = $6 }
        END { if (n) printf "\nMédia %.1f fps, pior trecho %.1f fps, engasgos %.1f%%, memória até %d MB, bateria de %s a %s °C\n", f / n, min, e / n, m, b0, b
              else print "\nNenhuma medida: abra um jogo enquanto o log roda." }' "$1"
    echo "Arquivos em $(dirname "$1")"
}

comando="${1:-ajuda}"
(($# == 0)) || shift
case "$comando" in
    instalar) aparelho; instalar "$@" ;;
    tela) aparelho; tela ;;
    log) aparelho; log "$@" ;;
    tudo) aparelho; instalar "$@"; tela; log ;;
    *) sed -n '2,6s/^# \{0,1\}//p' "$0" ;;
esac
