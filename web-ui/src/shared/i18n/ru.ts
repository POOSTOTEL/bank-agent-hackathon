/** All interface texts. Components take them from here; texts of server errors come from the facade. */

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
  common: {
    productName: 'Бизнес-ассистент',
    close: 'Закрыть',
    retry: 'Повторить',
    loading: 'Загружаю…',
    signOut: 'Выйти',
  },
  errors: {
    NETWORK_ERROR: 'Нет связи с сервером. Проверьте подключение к сети и повторите.',
    GATEWAY_UNAVAILABLE: 'Сервис временно недоступен. Повторите попытку через минуту.',
    GATEWAY_TIMEOUT:
      'Сервис не ответил вовремя. Повторите попытку; если это был платёж, сначала проверьте его состояние в карточке.',
    UNEXPECTED_RESPONSE:
      'Не удалось выполнить запрос. Повторите попытку, а если ошибка останется, обратитесь в поддержку.',
  },
  units: {
    milliseconds: 'мс',
    seconds: 'с',
  },
  sources: {
    label: 'Источники',
    reference: 'референс',
    type: {
      CLIENT_PROFILE: 'Профиль клиента',
      ACCOUNT_BALANCE: 'Остаток по счёту',
      COUNTERPARTY_DIRECTORY: 'Справочник контрагентов',
      PAYMENT_DOCUMENT: 'Платёжный документ',
      USER_REQUEST: 'Ваш запрос',
      SERVICE_DEFAULT: 'Значение по умолчанию',
    },
  },
  login: {
    title: 'Вход в демо-банк',
    hint: 'Выберите клиента, от имени которого будет работать ассистент. Все данные синтетические.',
    sessionExpired: 'Сессия завершилась. Войдите снова, чтобы продолжить.',
    noClients: 'Демо-клиенты не настроены. Проверьте настройку DEMO_CLIENT_IDS сервиса chat-facade.',
    clientListLabel: 'Демо-клиенты',
    clientTypeUnknown: 'Тип не указан',
    clientType: {
      LEGAL_ENTITY: 'Юридическое лицо',
      SOLE_PROPRIETOR: 'ИП',
    },
    unp: 'УНП',
    accounts: (count: number) =>
      count === 0 ? 'нет счетов' : counted(count, ['счёт', 'счёта', 'счетов']),
  },
  nav: {
    label: 'Разделы',
    chat: 'Чат',
    audit: 'Журнал',
    models: 'Модели',
  },
  theme: {
    switchToLight: 'Светлая тема',
    switchToDark: 'Тёмная тема',
  },
  chat: {
    title: 'Чат с ассистентом',
    feedLabel: 'Сообщения',
    listLabel: 'Чаты',
    openList: 'Чаты',
    newChat: 'Новый чат',
    noChats: 'Чатов пока нет. Первый появится после вашего сообщения.',
    untitled: 'Без названия',
    emptyTitle: 'Чем помочь?',
    emptyHint:
      'Ассистент сам получает данные из банка, показывает, на чём основан ответ, и не отправляет платёж без вашего подтверждения кодом.',
    examples: [
      'Какие у меня счета и сколько на них денег?',
      'Когда я последний раз платил Альфе?',
      'Повтори последний платёж Альфе',
      'Хватит ли денег до конца месяца?',
      'Переведи денег',
      'Почему ты так решил?',
    ],
    inputLabel: 'Сообщение ассистенту',
    inputPlaceholder: 'Напишите запрос…',
    send: 'Отправить',
    thinking: 'Ассистент думает…',
    loadOlder: 'Показать более ранние сообщения',
    discardFailed: 'Не отправлять',
    authorAgent: 'Ассистент',
    authorEvent: 'Событие по платежу',
    authorUser: 'Вы',
    voiceBadge: 'голосом',
    voiceMessage: 'Голосовое сообщение',
    modelProfile: 'модель:',
    turnFailed: 'Не удалось получить ответ. Повторите запрос.',
    turnIncomplete:
      'Ответ неполный: ассистент исчерпал предел шагов или времени. Уточните запрос или повторите его.',
    clarificationTitle: 'Чего не хватает для продолжения',
    clarificationReason: 'Зачем это нужно:',
  },
  answer: {
    facts: 'Факты',
    assumptions: 'Допущения',
    gaps: 'Чего не хватает',
    noSource: 'Источник не указан',
    basis: 'Основание:',
    caveat: 'Может оказаться неверным:',
    impact: 'Как влияет на вывод:',
  },
  steps: {
    title: (count: number) => `Шаги ассистента: ${count}`,
    error: 'Ошибка:',
    status: {
      SUCCEEDED: 'выполнен',
      FAILED: 'не выполнен',
    },
    type: {
      TEXT_NORMALIZATION: 'Разбор запроса',
      TOOL_CALL: 'Вызов инструмента',
      FINAL_ANSWER: 'Ответ',
      CLARIFICATION: 'Уточняющий вопрос',
      DIALOG_EVENT: 'Событие диалога',
    },
    tool: {
      get_client_profile: 'Профиль и счета клиента',
      get_balances: 'Остатки по счетам',
      find_counterparties: 'Поиск контрагента',
      find_payments: 'Поиск платежей',
      prepare_payment: 'Подготовка черновика платежа',
      get_pending_payment: 'Платёж, ожидающий подтверждения',
      cancel_payment: 'Отмена платежа',
      request_otp_dialog: 'Запрос окна подтверждения',
      forecast_cash_flow: 'Прогноз достаточности средств',
      get_reasoning_trace: 'Шаги прошлого ответа',
    },
  },
  payment: {
    cardLabel: 'Черновик платежа',
    cardTitle: 'Черновик платежа',
    recipientBank: 'Банк получателя',
    bic: 'БИК',
    sourcesTitle: 'Источник реквизитов',
    warningAvailable: 'Доступно',
    warningRequired: 'нужно',
    warningShortfall: 'не хватает',
    timeLeft: 'На подтверждение осталось',
    confirm: 'Подтвердить',
    cancel: 'Отменить',
    documentStatusLabel: 'Статус документа в банке:',
    bankReference: 'референс',
    field: {
      AMOUNT: 'Сумма',
      PURPOSE: 'Назначение',
      PAYER_ACCOUNT: 'Счёт списания',
      RECIPIENT_NAME: 'Получатель',
      RECIPIENT_UNP: 'УНП',
      RECIPIENT_ACCOUNT: 'Счёт получателя',
      RECIPIENT_BANK_NAME: 'Банк получателя',
      RECIPIENT_BANK_BIC: 'БИК банка',
    },
    status: {
      AWAITING_CONFIRMATION: 'Ожидает подтверждения',
      CONFIRMED: 'Принят банком',
      CANCELLED: 'Отменён',
      EXPIRED: 'Срок истёк',
      FAILED: 'Не подтверждён',
    },
    statusText: {
      AWAITING_CONFIRMATION: 'Платёж ожидает вашего подтверждения.',
      CONFIRMED: 'Платёж подписан и принят банком.',
      CANCELLED: 'Платёж отменён, в банк он не отправлен.',
      EXPIRED:
        'Срок подтверждения истёк, платёж не отправлен. Попросите ассистента подготовить его заново.',
      FAILED: 'Платёж не подтверждён и не отправлен.',
    },
    closeReason: {
      USER_CANCELLED: 'Платёж отменён, в банк он не отправлен.',
      SUPERSEDED: 'Этот черновик заменён новым и больше не действует.',
      CONFIRMATION_TIMEOUT:
        'Срок подтверждения истёк, платёж не отправлен. Попросите ассистента подготовить его заново.',
      OTP_ATTEMPTS_EXHAUSTED:
        'Попытки ввода кода закончились, платёж не отправлен. Попросите ассистента подготовить его заново.',
      BANK_REJECTED:
        'Банк отклонил подпись, платёж не отправлен. Попросите ассистента подготовить его заново.',
    },
    documentStatus: {
      DRAFT: 'Черновик',
      READY_TO_SIGN: 'Готов к подписи',
      AWAITING_SECOND_SIGNATURE: 'Ожидает второй подписи',
      ACCEPTED: 'Принят банком',
      EXECUTED: 'Исполнен',
      REJECTED: 'Отклонён',
      UNKNOWN: 'Статус неизвестен',
    },
  },
  otp: {
    title: 'Подтверждение платежа',
    codeLabel: 'Код из СМС',
    submit: 'Подтвердить платёж',
    checking: 'Проверяю код…',
    bankReference: 'Референс в банке:',
    attemptsLeft: (count: number) =>
      count === 0
        ? 'Попыток не осталось.'
        : `Осталось ${counted(count, ['попытка', 'попытки', 'попыток'])}.`,
  },
  overview: {
    title: 'Счета и платежи',
    open: 'Счета и платежи',
    refresh: 'Обновить',
    balances: 'Балансы',
    noAccounts: 'У клиента нет счетов.',
    total: 'Итого:',
    recentPayments: 'Последние платежи',
    noPayments: 'Платежей пока нет.',
    recipientMissing: 'Получатель не указан',
    amountMissing: 'Сумма не указана',
    section: {
      BALANCES: 'Балансы',
      RECENT_PAYMENTS: 'Последние платежи',
    },
  },
  voice: {
    start: 'Записать голосовое сообщение',
    requesting: 'Запрашиваю доступ к микрофону…',
    recording: 'Идёт запись',
    cancel: 'Отменить запись',
    send: 'Отправить запись',
    emptyRecording: 'Запись получилась пустой. Попробуйте ещё раз или напишите запрос текстом.',
    microphoneUnavailable:
      'Нет доступа к микрофону. Разрешите его в настройках браузера или напишите запрос текстом.',
  },
  audit: {
    title: 'Журнал операций',
    filterType: 'Тип события',
    allTypes: 'Все типы',
    filterChat: 'Чат',
    allChats: 'Все чаты',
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
    chatProfileTitle: 'Модель для чата',
    chatProfileLabel: 'Профиль, которым ассистент отвечает в чате',
    defaultProfile: (profile: string | null) =>
      profile === null ? 'По умолчанию' : `По умолчанию (${profile})`,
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
}
