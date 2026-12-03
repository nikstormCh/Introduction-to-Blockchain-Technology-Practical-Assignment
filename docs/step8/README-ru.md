# Шаг 8. Итоговые эксперименты

[Полный отчёт на английском](Final-Report.md) · [Результаты измерений](measurements.md) · [FR, NFR и UC](traceability.md) · [Все позиции раскрытия](positions.md)

## Один живой запрос к Groq

В корне проекта откройте PowerShell и выполните:

~~~powershell
.\scripts\Start-Step8Evaluation.ps1 -LiveDemoOnly
~~~

Скрипт подготовит отдельные PostgreSQL и Hardhat, выполнит проверки, создаст временный ключ подписи и откроет формы в отдельном фоновом браузере. В приглашении **Groq API key (one live request)** введите ключ. Если ключ уже задан в переменной текущего процесса GROQ_API_KEY, приложение использует её. Модель по умолчанию — openai/gpt-oss-20b. Параметр PROOF_MODEL_ID позволяет выбрать доступную вам модель. Пользовательская БД, её пароль и существующий receipt-signer.p12 для этого запуска не требуются.

Живой запуск отправляет один текстовый вопрос о цвете эстонского флага через форму оператора. Он записывает ответ Groq, скачивает раскрытие позиции 1 и проверяет его через форму Investigator после остановки тестовой БД. Измерительная матрица из 15 конфигураций в этом режиме пропускается. Если запрос завершится ошибкой провайдера, скрипт сохранит доступный исход и сообщит, на каком этапе остановился. Для повторной попытки выполните ту же команду, она использует новый каталог.

Последняя строка успешного запуска **Completed** содержит путь вида target/step8/идентификатор. Для дополнения отчёта возьмите из этого каталога:

| Файл | Что брать в отчёт |
| --- | --- |
| submission.json | Фактический selectedModelId, ответ модели, acceptedRequestId и хеш транзакции |
| model-http-ns.txt | Время HTTP-вызова Groq от отправки до получения тела ответа. Деление на 1 000 000 переводит наносекунды в миллисекунды |
| VALID.json, INVALID.json | Исходы независимой проверки и фактическое время UTC |
| operator.png, VALID.png, INVALID.png | Снимки живого сценария |

В опубликованной версии скриншоты и отдельный HTTP-замер относятся к контролируемому локальному ответу. Для подтверждения O3 добавьте результат живого запуска под **Browser demonstration**. Данные и числа из сравнительных экспериментов продолжают относиться к контролируемой серии.

## Воспроизвести сравнение без ключей

~~~powershell
.\scripts\Start-Step8Evaluation.ps1
~~~

Требуются PowerShell на Windows, JDK 21 с java и keytool в PATH, PostgreSQL 18 с initdb и pg_ctl, Node.js, зависимости blockchain/package-lock.json, Microsoft Edge и пакет Playwright для Node.js. Maven Wrapper входит в проект. Проверенная конфигурация использовала Node 24.22.1, Hardhat 3.21.2, Edge 158.0.4370.45 и Playwright 1.62.1. При первой сборке Maven и Hardhat понадобится доступ к зависимостям. Нестандартный путь к PostgreSQL задаётся через -PostgresBin.

Если blockchain/node_modules отсутствует:

~~~powershell
Push-Location .\blockchain
try { npm ci } finally { Pop-Location }
~~~

Если команда node не находит playwright, скрипт использует локальную среду Codex при её наличии. Для отдельной установки на другом компьютере:

~~~powershell
npm install --prefix .\target\step8-browser playwright@1.62.1
$env:NODE_PATH = (Resolve-Path .\target\step8-browser\node_modules).Path
~~~

Скрипт собирает контракт, разворачивает его на новом узле Hardhat с chain ID 31337 и запускает регрессионные тесты на временном кластере PostgreSQL. Отдельная таблица обычного журнала создаётся только в этой базе. После тестов скрипт перезапускает базу, экспортирует доказательства, останавливает базу и выполняет проверку. В конце временные службы останавливаются. Ссылка на транзакцию относится к истории конкретного запуска. Чтобы получить проверяемый пакет на новой сети, повторите эксперимент.

## Пересчитать таблицы и рисунок

Исходные файлы опубликованной серии лежат в [results](results). Для пересчёта требуется Python 3 и ReportLab (использовалась версия 4.4.9). Из корня проекта:

~~~powershell
python .\scripts\Summarize-Step8.py .\docs\step8\results .\target\step8-tables
~~~

В среде проекта есть также Python с установленным ReportLab:

~~~powershell
$python = Join-Path $env:USERPROFILE '.cache/codex-runtimes/codex-primary-runtime/dependencies/python/python.exe'
& $python .\scripts\Summarize-Step8.py .\docs\step8\results .\target\step8-tables
~~~

Для новой серии замените первый путь каталогом из строки **Completed** обычного запуска. Скрипт проверяет точный набор конфигураций, повторов и позиций, соответствие UUID, статусы и произведение gasUsed × effectiveGasPrice. Затем он создаёт measurements.md, positions.md и request-duration.svg. Время и комиссии новых серий могут измениться. Знаки парных разностей сохраняются.

## Файлы исходной серии

| Файл | Одна запись или назначение |
| --- | --- |
| requests.jsonl | Одна конфигурация, повтор и режим. Поля с суффиксом Ns в наносекундах. Суммы в Wei. Из 1 575 строк 225 относятся к прогреву |
| disclosures.jsonl | Одно раскрытие позиции в режиме SIGNED или CHAIN. Поля размера в байтах UTF-8. Отрицательный repetition обозначает прогрев |
| checks.jsonl | Одна независимая подмена или проверка отсутствующей ссылки с ожидаемым и фактическим результатами |
| environment.json, source-files.json | Сведения о стенде, развёртывании и SHA-256 исходных файлов прогона. Это учитывает локальные изменения сверх gitHead |
| contract-test.txt, regression.json, restart.json, database-access.json, unavailable-rpc.json | Результаты теста Solidity-контракта, Java-тестов, перезапуска, проверки привилегий и отключения RPC |
| disclosure.json, altered.json, signer.cer | Оригинал, изменённый пакет и публичный сертификат из демонстрации |
| submission.json, model-http-ns.txt, VALID.json, INVALID.json и PNG | Фактические ответы и изображения из браузерного сценария |

Подробное определение таймеров, ограничения стенда и выводы приведены в [разделах Implementation, Evaluation и Discussion](Final-Report.md).
