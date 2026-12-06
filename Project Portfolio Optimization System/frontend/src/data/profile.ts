export type ProfileActivity = {
  id: string;
  time: string;
  title: string;
  detail: string;
  tone: "accent" | "signal" | "amber" | "mute";
};

export type ProfileCompetence = {
  id: string;
  label: string;
  level: number;
  hint: string;
};

export const currentUser = {
  id: "USR-1042",
  firstName: "Анна",
  lastName: "Иванова",
  shortName: "Иванова А.",
  initials: "АИ",
  title: "Эксперт по портфелю",
  role: "Эксперт",
  department: "Инвестиционный комитет",
  organization: "Enterprise Capital",
  email: "a.ivanova@enterprise.local",
  phone: "+7 (495) 120-44-18",
  location: "Москва · UTC+3",
  joined: "март 2023",
  bio: "Ведёт цикл отбора инвестиционных проектов: оценка, бюджетные ограничения и проверка связей. Фокус — прозрачные решения.",
  access: ["Реестр проектов", "Оптимизация", "Утверждение сценариев", "Экспорт отчётов"],
  stats: [
    { label: "Сценарии", value: "47", hint: "за 12 мес." },
    { label: "Утверждено", value: "18", hint: "портфелей" },
    { label: "Средний балл", value: "0.81", hint: "отбор" },
    { label: "Бюджет", value: "2,4 млрд Br", hint: "под контролем" },
  ],
  competences: [
    {
      id: "saw",
      label: "Многокритериальная оценка",
      level: 0.92,
      hint: "Веса, шкала и чувствительность",
    },
    {
      id: "knapsack",
      label: "Отбор в бюджете",
      level: 0.86,
      hint: "Лимит и ценность на рубль",
    },
    {
      id: "deps",
      label: "Связи инициатив",
      level: 0.78,
      hint: "Валидация комбинаций и конфликты",
    },
    {
      id: "governance",
      label: "Регламент комитета",
      level: 0.84,
      hint: "Протоколы ИК и трассируемость",
    },
  ] satisfies ProfileCompetence[],
  activity: [
    {
      id: "a1",
      time: "Сегодня · 14:22",
      title: "Сценарий Q4 зафиксирован",
      detail: "Отобрано 9 проектов · сумма баллов 7.42 · бюджет 94%",
      tone: "accent",
    },
    {
      id: "a2",
      time: "Вчера · 18:05",
      title: "Связь двух инициатив",
      detail: "Конфликт устранён: исключён кандидат со слабым эффектом",
      tone: "amber",
    },
    {
      id: "a3",
      time: "12 ноя · 11:40",
      title: "Импорт реестра",
      detail: "24 кандидата загружены и переданы на оценку",
      tone: "signal",
    },
    {
      id: "a4",
      time: "08 ноя · 09:15",
      title: "Отчёт для ИК",
      detail: "Сравнение базового сценария и снижения эффекта на 10%",
      tone: "mute",
    },
  ] satisfies ProfileActivity[],
  preferences: {
    theme: "Системная",
    locale: "ru-RU",
    notifications: "Этапы сценария · утверждения",
    defaultView: "Пространственный реестр",
  },
};
