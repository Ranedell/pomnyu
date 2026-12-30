Напоминания и заметки для Android 8 и новее. Голосовой ввод работает на телефоне без подключения к интернету.

## Установка

Скачайте **один APK** из раздела **Assets**. Если не знаете архитектуру устройства, выберите **[универсальный APK](https://github.com/Ranedell/pomnyu/releases/download/v1.6.0/Pomnyu-1.6.0-universal.apk)**. Это тот же файл, который отправлен в RuStore.

| Файл | Для каких устройств | Размер |
| --- | --- | ---: |
| [universal](https://github.com/Ranedell/pomnyu/releases/download/v1.6.0/Pomnyu-1.6.0-universal.apk) | Все поддерживаемые архитектуры | 98,2 МБ |
| [arm64-v8a](https://github.com/Ranedell/pomnyu/releases/download/v1.6.0/Pomnyu-1.6.0-arm64-v8a.apk) | Большинство современных смартфонов и планшетов | 87,8 МБ |
| [armeabi-v7a](https://github.com/Ranedell/pomnyu/releases/download/v1.6.0/Pomnyu-1.6.0-armeabi-v7a.apk) | 32-битные устройства ARM | 51,9 МБ |
| [x86_64](https://github.com/Ranedell/pomnyu/releases/download/v1.6.0/Pomnyu-1.6.0-x86_64.apk) | 64-битные устройства и эмуляторы x86 | 52,2 МБ |
| [x86](https://github.com/Ranedell/pomnyu/releases/download/v1.6.0/Pomnyu-1.6.0-x86.apk) | 32-битные устройства и эмуляторы x86 | 52,2 МБ |

Все варианты подписаны одним ключом. Устанавливайте обновление поверх основной версии «Помню». Отдельное приложение «Помню Тест» хранит свои данные независимо.

## Что попробовать

- Продиктуйте «Завтра в восемь вечера позвонить маме». Проверьте текст задачи и время перед сохранением.
- На ARM64 откройте **Настройки → Голосовой ввод** и сравните Vosk с TinyASR. Для остальных архитектур доступен Vosk.
- Настройте будильник, повтор по дням недели и перенос из уведомления.
- Добавьте в заметку список, фото или рисунок. Синхронизация через Яндекс Диск включается по желанию. Для изображений нужно отдельное согласие.

## Проверка загрузки

Пакет `ru.pomnyu.reminders` · версия `1.6.0` · код `21`

Сверьте SHA-256 скачанного APK с [контрольными суммами](https://github.com/Ranedell/pomnyu/releases/download/v1.6.0/SHA256SUMS.txt). В PowerShell используйте `Get-FileHash .\Pomnyu-1.6.0-universal.apk -Algorithm SHA256`, подставив имя своего файла.

[Политика конфиденциальности](https://pomnyu-privacy.appealingchasm5.chatgpt.site/) · [Поддержка](mailto:ranedell@yandex.ru)
