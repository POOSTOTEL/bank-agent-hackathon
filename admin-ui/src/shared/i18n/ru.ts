export const ru = {
  appTitle: 'Панель администратора',
  navLabel: 'Разделы панели',
  placeholder: 'Раздел в разработке.',
  sections: {
    overview: 'Обзор',
    journal: 'Журнал',
    trace: 'Трасса хода',
    models: 'Модели',
    dashboards: 'Дашборды',
    logs: 'Логи',
  },
  errors: {
    NETWORK_ERROR: 'Нет связи с сервером. Проверьте соединение и повторите.',
    GATEWAY_UNAVAILABLE: 'Сервис администрирования временно недоступен. Повторите через минуту.',
    GATEWAY_TIMEOUT: 'Сервис администрирования отвечает слишком долго. Повторите позже.',
    UNEXPECTED_RESPONSE: 'Не удалось получить ответ. Повторите запрос.',
  },
} as const
