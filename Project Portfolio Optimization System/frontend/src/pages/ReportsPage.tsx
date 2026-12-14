import { useEffect, useState } from "react";
import { motion } from "motion/react";
import { formatMoney, formatScore } from "../data/portfolio";
import { humanError } from "../lib/errors";
import { fadeUp, staggerContainer } from "../lib/motion";
import { cn } from "../lib/cn";
import { asNum } from "../lib/scoring";
import { getReport, listReports, type PortfolioReport } from "../lib/portfolioApi";

export function ReportsPage() {
  const [reports, setReports] = useState<PortfolioReport[]>([]);
  const [selected, setSelected] = useState<PortfolioReport | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    listReports()
      .then((rows) => {
        if (cancelled) return;
        setReports(rows);
        if (rows[0]) setSelected(rows[0]);
      })
      .catch((err) => {
        if (!cancelled) setError(humanError(err, "Не удалось загрузить отчёты"));
      });
    return () => {
      cancelled = true;
    };
  }, []);

  async function open(id: string) {
    setError(null);
    try {
      setSelected(await getReport(id));
    } catch (err) {
      setError(humanError(err, "Не удалось открыть отчёт"));
    }
  }

  return (
    <motion.div className="flex min-h-[calc(100svh-5.5rem)] flex-col gap-4" variants={staggerContainer} initial="hidden" animate="show">
      <motion.div variants={fadeUp} className="border-b border-hairline pb-4">
        <p className="meta mb-2">Отчёты · решение по портфелю</p>
        <h1 className="font-display text-3xl text-paper sm:text-4xl">Отчёты</h1>
        <p className="mt-2 max-w-xl text-[15px] text-mute">
          Состав, бюджет и исключения завершённого расчёта.
        </p>
      </motion.div>
      {error && <p className="text-[13px] text-reject">{error}</p>}
      <div className="grid min-h-0 flex-1 gap-4 lg:grid-cols-[minmax(0,22rem)_1fr]">
        <section className="overflow-hidden rounded-xl border border-hairline bg-panel">
          <header className="border-b border-hairline px-4 py-3">
            <h2 className="text-[14px] font-medium text-paper">Список</h2>
            <p className="mt-1 font-mono text-[10px] text-mute">{reports.length} шт.</p>
          </header>
          <ul className="max-h-[70svh] overflow-y-auto">
            {reports.length === 0 && <li className="px-4 py-8 text-sm text-mute">Отчётов пока нет.</li>}
            {reports.map((report) => (
              <li key={report.id}>
                <button
                  type="button"
                  onClick={() => open(report.id)}
                  className={cn(
                    "flex w-full flex-col gap-1 border-b border-hairline px-4 py-3 text-left hover:bg-panel-2",
                    selected?.id === report.id && "bg-panel-2",
                  )}
                >
                  <span className="text-[14px] text-paper">{new Date(report.generatedAt).toLocaleString("ru-RU")}</span>
                  <span className="font-mono text-[11px] text-mute">
                    {formatMoney(asNum(report.budgetUsed))} · {report.composition.length} пр.
                  </span>
                </button>
              </li>
            ))}
          </ul>
        </section>
        <section className="overflow-hidden rounded-xl border border-hairline bg-panel">
          {selected ? (
            <div>
              <header className="border-b border-hairline px-4 py-3">
                <h2 className="font-display text-2xl text-paper">Состав решения</h2>
                <p className="mt-1 font-mono text-[11px] text-mute">
                  Бюджет {formatMoney(asNum(selected.totalBudget))} · использовано {formatMoney(asNum(selected.budgetUsed))} · балл {formatScore(asNum(selected.objectiveValue))}
                </p>
              </header>
              <div className="grid gap-px border-b border-hairline bg-hairline sm:grid-cols-3">
                {selected.byDepartment.map((slice) => (
                  <div key={slice.departmentCode || "none"} className="bg-panel px-4 py-3">
                    <p className="meta">{slice.departmentName || slice.departmentCode || "Без подразделения"}</p>
                    <p className="num mt-1 text-sm text-paper">
                      {slice.projectCount} · {formatMoney(asNum(slice.budgetUsed))}
                    </p>
                  </div>
                ))}
              </div>
              <ul>
                {selected.composition.map((line) => (
                  <li key={line.projectId} className="flex items-center justify-between border-b border-hairline px-4 py-3">
                    <div>
                      <p className="text-[14px] text-paper">{line.title ?? line.projectCode}</p>
                      <p className="font-mono text-[11px] text-mute">{line.departmentCode} · {line.selectionFlag}</p>
                    </div>
                    <p className="num text-[13px] text-paper">{formatMoney(asNum(line.cost))}</p>
                  </li>
                ))}
              </ul>
              {selected.excluded.length > 0 && (
                <div className="px-4 py-3">
                  <p className="meta mb-2">Не вошли</p>
                  <ul className="space-y-1">
                    {selected.excluded.map((line) => (
                      <li key={line.projectId} className="flex justify-between text-[13px] text-mute">
                        <span>{line.title ?? line.projectCode}</span>
                        <span>{line.selectionReason}</span>
                      </li>
                    ))}
                  </ul>
                </div>
              )}
            </div>
          ) : (
            <div className="px-6 py-16 text-sm text-mute">Выберите отчёт.</div>
          )}
        </section>
      </div>
    </motion.div>
  );
}
