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
    busy: 'Сейчас занят другим участником',
    accounts: (count: number) =>
      count === 0 ? 'нет счетов' : counted(count, ['счёт', 'счёта', 'счетов']),
  },
  landing: {
    syntheticData: 'Все данные синтетические',
    clientApp: {
      title: 'Клиентское приложение',
      description: 'Ассистент для ИП: остатки, платежи и подтверждение по коду.',
    },
    adminPanel: {
      title: 'Админ-панель',
      description: 'Журнал операций, модели и сравнение, метрики.',
    },
  },
  theme: {
    switchToLight: 'Светлая тема',
    switchToDark: 'Тёмная тема',
  },
  module: {
    title: 'AI-помощник',
    close: 'Закрыть помощника',
    openHistory: 'История чатов',
    openAccounts: 'Мои счета',
  },
  embed: {
    waitingForHost: 'Ожидаем данные от приложения банка…',
  },
  chat: {
    title: 'Чат с ассистентом',
    feedLabel: 'Сообщения',
    listLabel: 'Чаты',
    historyTitle: 'История чатов',
    newChat: 'Новый чат',
    noChats: 'Чатов пока нет. Первый появится после вашего сообщения.',
    untitled: 'Без названия',
    today: 'Сегодня',
    yesterday: 'Вчера',
    emptyTitle: 'Здравствуйте! Чем помочь?',
    emptyHint:
      'Ассистент сам получает данные из банка, показывает, на чём основан ответ, и не отправляет платёж без вашего подтверждения кодом.',
    suggestionsLabel: 'Подсказки',
    suggestions: [
      'Когда я последний раз платил Альфе?',
      'Повтори последний платёж',
      'Хватит ли денег до конца месяца?',
      'Сколько у меня на счетах?',
    ],
    inputLabel: 'Сообщение ассистенту',
    inputPlaceholder: 'Сообщение',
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
    title: 'Шаги ассистента',
    stopped: 'На этом шаге ассистент остановился',
    needsInput: 'Нужно уточнение',
    /** What the assistant did, by tool: `done` after success, `failed` after an error. */
    tool: {
      get_client_profile: { done: 'Посмотрел профиль и счета', failed: 'Не удалось получить профиль и счета' },
      get_balances: { done: 'Проверил остатки по счетам', failed: 'Не удалось получить остатки' },
      find_counterparties: { done: 'Поискал получателя', failed: 'Не удалось найти получателя' },
      find_payments: { done: 'Поискал платежи', failed: 'Не удалось найти платежи' },
      summarize_payments: { done: 'Посчитал платежи', failed: 'Не удалось посчитать платежи' },
      prepare_payment: { done: 'Подготовил черновик платежа', failed: 'Не удалось подготовить черновик' },
      get_pending_payment: {
        done: 'Проверил платёж, ожидающий подтверждения',
        failed: 'Не удалось проверить ожидающий платёж',
      },
      cancel_payment: { done: 'Отменил платёж', failed: 'Не удалось отменить платёж' },
      request_otp_dialog: { done: 'Открыл подтверждение платежа', failed: 'Не удалось открыть подтверждение' },
      forecast_cash_flow: { done: 'Рассчитал прогноз', failed: 'Не удалось рассчитать прогноз' },
      get_reasoning_trace: {
        done: 'Посмотрел шаги прошлого ответа',
        failed: 'Не удалось получить шаги прошлого ответа',
      },
    },
    fallback: { done: 'Выполнил шаг', failed: 'Не удалось выполнить шаг' },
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
    draft: {
      title: 'Черновик платежа',
      open: 'Открыть',
      openLabel: 'Открыть черновик платежа',
      cancel: 'Отменить платёж',
      recipientRequisites: 'Реквизиты получателя',
      deadline: 'Подтвердить до',
    },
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
      CANCELLED: 'Платёж отменён: черновик в банке не подписан и исполнен не будет.',
      EXPIRED:
        'Срок подтверждения истёк, платёж не отправлен. Попросите ассистента подготовить его заново.',
      FAILED: 'Платёж не подтверждён и не отправлен.',
    },
    closeReason: {
      USER_CANCELLED: 'Платёж отменён: черновик в банке не подписан и исполнен не будет.',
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
    codeHint: '6 цифр',
    submit: 'Подтвердить платёж',
    checking: 'Проверяю код…',
    bankReference: 'Референс в банке:',
  },
  overview: {
    title: 'Мои счета',
    viewLabel: 'Раздел сводки',
    view: {
      balances: 'Счета',
      payments: 'Платежи',
    },
    refresh: 'Обновить',
    balances: 'Балансы',
    noAccounts: 'У клиента нет счетов.',
    total: 'Всего доступно на счетах',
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
}
