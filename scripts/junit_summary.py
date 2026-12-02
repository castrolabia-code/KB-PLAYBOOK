"""Resume los resultados JUnit de todos los módulos en Markdown (para GITHUB_STEP_SUMMARY)."""
import glob
import xml.etree.ElementTree as ET

rows, total = [], [0, 0, 0, 0]
for path in sorted(glob.glob("*/build/test-results/**/*.xml", recursive=True)):
    root = ET.parse(path).getroot()
    vals = [int(root.get(k, 0)) for k in ("tests", "failures", "errors", "skipped")]
    total = [a + b for a, b in zip(total, vals)]
    rows.append(f"| {path.split('/')[0]} | {root.get('name')} | {vals[0]} | {vals[1]} | {vals[2]} | {vals[3]} |")

print("### Pruebas unitarias")
print("| Módulo | Suite | Pruebas | Fallas | Errores | Omitidas |")
print("|---|---|---|---|---|---|")
print("\n".join(rows) if rows else "| - | sin resultados | 0 | 0 | 0 | 0 |")
print(f"\n**Total:** {total[0]} pruebas, {total[1]} fallas, {total[2]} errores, {total[3]} omitidas.")
