import { useState } from "react";
import { cn } from "../lib/cn";
import { AuditJournal } from "./AuditJournal";
import { AdminUsersPanel } from "./admin/AdminUsersPanel";
import { DepartmentsPanel, GoalsPanel, PeriodsPanel } from "./admin/ReferencePanels";

type AdminTab = "users" | "audit" | "departments" | "goals" | "periods";

const TABS: { id: AdminTab; label: string }[] = [
  { id: "users", label: "Пользователи" },
  { id: "audit", label: "Журнал аудита" },
  { id: "departments", label: "Подразделения" },
  { id: "goals", label: "Цели" },
  { id: "periods", label: "Периоды" },
];

export function AdminPage() {
  const [tab, setTab] = useState<AdminTab>("users");

  return (
    <div className="flex min-h-[calc(100svh-5.5rem)] flex-col gap-4">
      <div className="border-b border-hairline pb-6">
        <p className="meta mb-3">Администрирование</p>
        <h1 className="font-display text-4xl text-paper sm:text-5xl">Админ</h1>
        <p className="mt-2 text-[15px] text-mute">
          Учётные записи, журнал аудита и справочники портфеля
        </p>
        <div role="tablist" aria-label="Разделы администрирования" className="mt-5 flex flex-wrap gap-2">
          {TABS.map((item) => (
            <button
              key={item.id}
              type="button"
              role="tab"
              aria-selected={tab === item.id}
              className={cn(
                "rounded-md px-3.5 py-1.5 text-[14px] font-medium",
                tab === item.id ? "bg-panel-2 text-paper" : "text-mute hover:text-paper",
              )}
              onClick={() => setTab(item.id)}
            >
              {item.label}
            </button>
          ))}
        </div>
      </div>
      {tab === "users" && <AdminUsersPanel />}
      {tab === "audit" && <AuditJournal />}
      {tab === "departments" && <DepartmentsPanel />}
      {tab === "goals" && <GoalsPanel />}
      {tab === "periods" && <PeriodsPanel />}
    </div>
  );
}
