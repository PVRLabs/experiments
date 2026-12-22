set -eu
trap 'playwright-cli -s=djangovm close' EXIT
playwright-cli -s=djangovm open 'http://127.0.0.1:29091/?target=django&range=1h'
playwright-cli -s=djangovm resize 1500 1200
playwright-cli -s=djangovm run-code 'async page => {await page.waitForFunction(() => typeof state !== "undefined" && state.renderedSeriesQuery); await page.waitForTimeout(1500)}'
playwright-cli -s=djangovm screenshot --full-page --filename="$1.png"
date -u > "$1.capture"
