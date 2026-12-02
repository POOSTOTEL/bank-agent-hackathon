type PluralForms = [one: string, few: string, many: string]

function plural(count: number, [one, few, many]: PluralForms): string {
  const lastTwo = Math.abs(count) % 100
  const last = lastTwo % 10
  if (lastTwo >= 11 && lastTwo <= 14) {
    return many
  }
  if (last === 1) {
    return one
  }
  return last >= 2 && last <= 4 ? few : many
}

function counted(count: number, forms: PluralForms): string {
  return `${count} ${plural(count, forms)}`
}

export const ru = {
  appTitle: 'Панель администратора',
  navLabel: 'Разделы панели',
  sections: {
    overview: 'Обзор',
    journal: 'Журнал',
    trace: 'Трасса хода',
    models: 'Модели',
    dashboards: 'Дашборды',
    logs: 'Логи',
  },
  common: {
    retry: 'Повторить',
    loading: 'Загружаю…',
    emptyValue: '—',
  },
  units: {
    milliseconds: 'мс',
    seconds: 'с',
  },
  errors: {
    NETWORK_ERROR: 'Нет связи с сервером. Проверьте соединение и повторите.',
    GATEWAY_UNAVAILABLE: 'Сервис администрирования временно недоступен. Повторите через минуту.',
    GATEWAY_TIMEOUT: 'Сервис администрирования отвечает слишком долго. Повторите позже.',
    UNEXPECTED_RESPONSE: 'Не удалось получить ответ. Повторите запрос.',
  },
  journal: {
    title: 'Журнал',
    filterType: 'Тип события',
    allTypes: 'Все типы',
    filterClient: 'Клиент (id)',
    filterChat: 'Чат (id)',
    filterTurn: 'Ход (id)',
    filterTrace: 'traceId',
    filterFrom: 'С',
    filterTo: 'По',
    apply: 'Показать',
    reset: 'Сбросить',
    empty: 'Событий по этим условиям нет. Измените фильтры или выполните действие в чате.',
    loadMore: 'Показать ещё',
    columnTime: 'Время',
    columnType: 'Событие',
    columnService: 'Сервис',
    columnDetails: 'Содержание',
    payload: 'Все поля события',
    traceLink: 'Трасса хода',
    logsLink: 'Логи',
    confirmationMark: 'подтверждение',
    emptyValue: '—',
    type: {
      USER_MESSAGE: 'Сообщение пользователя',
      AGENT_REPLY: 'Ответ ассистента',
      LLM_CALL: 'Вызов модели',
      TOOL_CALL: 'Вызов инструмента',
      BANK_API_CALL: 'Вызов API банка',
      PAYMENT_DRAFT_PREPARED: 'Черновик платежа подготовлен',
      CONFIRMATION_REQUESTED: 'Запрошено подтверждение',
      PAYMENT_CONFIRMED: 'Платёж подтверждён',
      PAYMENT_CANCELLED: 'Платёж отменён',
      CONFIRMATION_EXPIRED: 'Срок подтверждения истёк',
      ERROR: 'Ошибка',
    },
  },
  models: {
    title: 'Модели',
    compareTitle: 'Сравнение моделей',
    compareHint:
      'Эталонные сценарии прогоняются на выбранных профилях: первый шаг модели сверяется с ожидаемым инструментом и параметрами. Инструменты при этом не выполняются.',
    profilesLegend: 'Профили для сравнения',
    start: 'Запустить сравнение',
    resultsTitle: 'Результаты',
    noRuns: 'Сравнений пока не было. Выберите профили и запустите первое.',
    runLabel: 'Прогон',
    scenarioCount: (count: number) => counted(count, ['сценарий', 'сценария', 'сценариев']),
    columnProfile: 'Профиль',
    columnToolAccuracy: 'Верный инструмент',
    columnArgumentAccuracy: 'Верные параметры',
    columnLatency: 'Задержка p50 / p95',
    columnTokens: 'Токены: запрос / ответ',
    columnCost: 'Стоимость',
    columnFailures: 'Сбои',
    noPrice: 'цена не задана',
    scenariosTitle: (profile: string) => `Разбор по сценариям: ${profile}`,
    expected: 'Ожидалось:',
    actual: 'получено:',
    noOutcome: 'нет ответа',
    toolMatched: 'инструмент верный',
    toolMismatched: 'инструмент неверный',
    argumentsMatched: 'параметры верные',
    argumentsMismatched: 'параметры неверные',
    scenarioError: 'ошибка',
    toolMode: {
      NATIVE: 'встроенный вызов инструментов',
      JSON: 'инструменты через JSON',
    },
    runStatus: {
      QUEUED: 'В очереди',
      RUNNING: 'Выполняется',
      COMPLETED: 'Завершён',
      FAILED: 'Завершён с ошибкой',
    },
    finalKind: {
      ANSWER: 'ответ без инструмента',
      CLARIFICATION: 'уточняющий вопрос',
    },
  },
  trace: {
    title: 'Трасса хода',
    turn: 'Ход',
    chat: 'Чат',
    client: 'Клиент',
    status: 'Состояние',
    auditPending:
      'Вызовы хода ещё не попали в журнал: события доставляются асинхронно. Обновите страницу через несколько секунд.',
    refresh: 'Обновить',
    stepsTitle: 'Шаги агента',
    noSteps: 'Шагов пока нет.',
    stepFailed: 'сбой',
    stepSucceeded: 'успех',
    callsTitle: 'Вызовы модели, инструментов и банка',
    noCalls: 'Вызовов нет.',
    columnTime: 'Время',
    columnType: 'Вызов',
    columnDetails: 'Подробности',
    prompt: 'промпт',
    tokens: 'токены',
    logsLink: 'Логи по traceId',
    backToJournal: 'К журналу',
    stepType: {
      TEXT_NORMALIZATION: 'Нормализация текста',
      TOOL_CALL: 'Вызов инструмента',
      FINAL_ANSWER: 'Итоговый ответ',
      CLARIFICATION: 'Уточнение',
      DIALOG_EVENT: 'Событие диалога',
    },
  },
  overview: {
    title: 'Обзор',
    servicesTitle: 'Состояние сервисов',
    columnService: 'Сервис',
    columnState: 'Состояние',
    columnLatency: 'Ответ за',
    up: 'Работает',
    down: 'Не отвечает',
    refresh: 'Обновить',
    panelsTitle: 'Нагрузка и ошибки',
    panelTurns: 'Ходы в минуту',
    panelTurnP95: 'Длительность хода',
    panelErrors: 'Ошибки сервисов',
    panelTokens: 'Токены в минуту',
  },
  grafana: {
    disabled: 'Наблюдаемость не включена: запустите стенд с профилем observability',
    checking: 'Проверяю доступность Grafana…',
    dashboardsTitle: 'Дашборды',
    dashboardSwitcher: 'Дашборд',
    dashboard: {
      'bank-agent-services': 'Сервисы',
      'bank-agent-agent-llm': 'Агент и LLM',
      'bank-agent-audit': 'Аудит',
    },
    logsTitle: 'Логи',
    traceIdLabel: 'traceId',
    apply: 'Показать',
    reset: 'Сбросить',
  },
} as const
