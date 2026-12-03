# Шаг 6. Обновление, экспорт и независимая проверка

Эта инструкция предназначена для существующей базы после шагов 3–5. Все команды выполняются в PowerShell. Каталог проекта — D:\Programming\Introduction-to-Blockchain-Technology-Practical-Assignment.

Для полного прохода нужны работающий PostgreSQL, локальный узел Hardhat с развёрнутым ReceiptRegistry, принятый запрос и открытый сертификат того ключа, которым подписана его квитанция.

## 1. Запустить существующий PostgreSQL

Connection refused означает, что соединение с сервером по указанному адресу и порту установить не удалось. До проверки пароля соединение ещё не дошло.

На этой машине найден существующий кластер PostgreSQL 18 в C:\Program Files\PostgreSQL\18\data. Его последние параметры запуска указывают 127.0.0.1:5432. На момент подготовки инструкции кластер остановлен.

В отдельном окне PowerShell A выполните:

~~~powershell
Set-Location 'D:\Programming\Introduction-to-Blockchain-Technology-Practical-Assignment'
New-Item -ItemType Directory -Force -Path .\target | Out-Null
$pg = 'C:\Program Files\PostgreSQL\18\bin'
$data = 'C:\Program Files\PostgreSQL\18\data'
& "$pg\pg_ctl.exe" -D $data status
& "$pg\pg_ctl.exe" -D $data -l "$PWD\target\postgres-step6.log" -o '-h 127.0.0.1 -p 5432' -w start
& "$pg\pg_isready.exe" -h 127.0.0.1 -p 5432
~~~

Для уже работающего кластера достаточно последней проверки. Ожидаемый ответ — accepting connections. При неудаче запуска прочитайте журнал:

~~~powershell
Get-Content .\target\postgres-step6.log -Tail 60
~~~

Оставьте это окно открытым до завершения работы. Для сервера, запущенного через pg_ctl, Ctrl+C в общей консоли с Java может остановить дочерние процессы. Поэтому Java запускайте в другом окне.

Используйте существующий каталог данных. Запуск initdb и повторное создание базы для обновления не требуются.

## 2. Проверить базу и применить миграцию

Откройте рабочее окно PowerShell C в корне проекта:

~~~powershell
Set-Location 'D:\Programming\Introduction-to-Blockchain-Technology-Practical-Assignment'
$pg = 'C:\Program Files\PostgreSQL\18\bin'
& "$pg\psql.exe" -X -W -h 127.0.0.1 -p 5432 -U postgres -d proof_of_prompt -v ON_ERROR_STOP=1 -c "SELECT current_database(), current_user; SELECT to_regclass('proof_of_prompt.accepted_requests'), to_regclass('proof_of_prompt.request_messages'), to_regclass('proof_of_prompt.model_executions');"
~~~

Введите пароль владельца базы postgres. Ожидаются имя базы proof_of_prompt и три существующие таблицы.

Если отсутствует только model_executions, сначала примените миграцию шага 4:

~~~powershell
& "$pg\psql.exe" -X -W -h 127.0.0.1 -p 5432 -U postgres -d proof_of_prompt -v ON_ERROR_STOP=1 -v app_role=proof_of_prompt_app -f .\src\main\resources\db\step4-model-executions.sql
~~~

Затем примените миграцию шага 6:

~~~powershell
& "$pg\psql.exe" -X -W -h 127.0.0.1 -p 5432 -U postgres -d proof_of_prompt -v ON_ERROR_STOP=1 -v app_role=proof_of_prompt_app -f .\src\main\resources\db\step6-blockchain-references.sql
if ($LASTEXITCODE -ne 0) { throw 'Миграция шага 6 завершилась ошибкой' }
~~~

Ожидаемый вывод содержит BEGIN, CREATE TABLE, GRANT и COMMIT. Повторное применение миграции сохраняет существующие ссылки.

Проверьте новую таблицу:

~~~powershell
& "$pg\psql.exe" -X -W -h 127.0.0.1 -p 5432 -U postgres -d proof_of_prompt -c '\d proof_of_prompt.blockchain_references'
~~~

Если база proof_of_prompt или таблицы шага 3 не найдены, проверьте, что запущен исходный кластер с вашими данными. Скрипт Initialize-EvidenceDatabase.ps1 предназначен для первоначальной установки и создаёт новую базу и роль.

## 3. Запустить локальный блокчейн

В отдельном окне PowerShell B:

~~~powershell
Set-Location 'D:\Programming\Introduction-to-Blockchain-Technology-Practical-Assignment\blockchain'
node --version
$env:PROOF_BLOCKCHAIN_RPC_URL = 'http://127.0.0.1:8545'
$env:PROOF_BLOCKCHAIN_CHAIN_ID = '31337'
npx hardhat node --network hardhatMainnet --hostname 127.0.0.1 --port 8545
~~~

При отсутствии node_modules сначала выполните npm ci из этого каталога.

Оставьте узел работающим. Новый запуск локального узла создаёт новую историю. Старые ссылки на транзакции проверяются только в той истории, где эти транзакции появились.

## 4. Развернуть реестр

В рабочем окне C выполните:

~~~powershell
Set-Location 'D:\Programming\Introduction-to-Blockchain-Technology-Practical-Assignment\blockchain'
$env:PROOF_BLOCKCHAIN_RPC_URL = 'http://127.0.0.1:8545'
$env:PROOF_BLOCKCHAIN_CHAIN_ID = '31337'
$deploymentId = 'step6-' + (Get-Date -Format 'yyyyMMdd-HHmmss')
npx hardhat ignition deploy ignition/modules/ReceiptRegistry.ts --network localhost --parameters ../docs/step6/receipt-registry-parameters.json --deployment-id $deploymentId
if ($LASTEXITCODE -ne 0) { throw 'Развёртывание реестра завершилось ошибкой' }
$addresses = Get-Content -Raw "ignition/deployments/$deploymentId/deployed_addresses.json" | ConvertFrom-Json
$registryAddress = $addresses.'ReceiptRegistryModule#ReceiptRegistry'
$registryAddress
Set-Location ..
~~~

В подготовленном JSON указан публичный адрес первого стандартного аккаунта локального Hardhat — 0xf39fd6e51aad88f6f4ce6ab8827279cfffb92266. Этот аккаунт выступает издателем квитанций. Для другого издателя измените publisher в JSON и передайте тот же адрес скрипту подготовки.

Отдельный deployment ID создаёт журнал этого развёртывания. Для продолжения работы с ещё работающим реестром можно использовать его известный адрес и перейти к следующему пункту.

## 5. Подготовить файлы и настройки оператора

В том же окне C, из корня проекта:

~~~powershell
. .\scripts\Prepare-Step6.ps1 -RegistryAddress $registryAddress
~~~

В начале команды стоят две точки, разделённые пробелом. Такой запуск сохраняет настройки и переменные скрипта в текущем окне PowerShell.

Скрипт выполнит компиляцию, подготовит classpath и экспортирует публичный сертификат из существующего файла %LOCALAPPDATA%\ProofOfPrompt\receipt-signer.p12. Введите пароль этого файла, затем пароль роли proof_of_prompt_app. Пароли вводятся в консоли и остаются в памяти процесса.

Для другого расположения ключа или издателя:

~~~powershell
. .\scripts\Prepare-Step6.ps1 -RegistryAddress $registryAddress -SigningKeystore 'D:\path\receipt-signer.p12' -PublisherAddress '0xPUBLIC_ADDRESS'
~~~

Последняя команда является шаблоном. Подставьте существующий путь и адрес издателя, переданный конструктору реестра.

После успешного запуска доступны переменные:

| Переменная | Содержимое |
| --- | --- |
| $step6ClassPath | Classpath для Java-команд |
| $step6Package | Общий Java package |
| $step6Directory | Новый каталог target/step6/<идентификатор запуска> |
| $step6Certificate | Публичный сертификат receipt-signer-public.pem |
| $step6Disclosure | Путь будущего файла disclosure.json |

Каждый запуск создаёт отдельный каталог для артефактов. Закрытый ключ остаётся в исходном хранилище. Для проверки старой квитанции нужен сертификат именно её подписанта.

## 6. Выбрать или создать запрос

Для текущей непрерывно работающей истории можно использовать существующий запрос. Просмотрите идентификаторы и число сообщений:

~~~powershell
& "$pg\psql.exe" -X -W -h 127.0.0.1 -p 5432 -U postgres -d proof_of_prompt -c 'SELECT accepted_request_id, message_count_in_request, request_accepted_at_utc FROM proof_of_prompt.accepted_requests ORDER BY request_accepted_at_utc DESC LIMIT 10;'
~~~

После запуска свежей сети или нового реестра удобнее создать новый запрос с исходным ключом. Это даст новый UUID без сохранённой ссылки на прежний реестр.

В отдельном окне PowerShell D:

~~~powershell
Set-Location 'D:\Programming\Introduction-to-Blockchain-Technology-Practical-Assignment'
$env:PROOF_SYSTEM_INSTRUCTION = 'Отвечай по-русски одним коротким предложением.'
.\scripts\Start-RequestWorkflow.ps1
~~~

Введите пароль существующего хранилища подписи, пароль роли приложения и ключ Groq. Дождитесь Started ProofOfPromptApplication.

Затем в окне C:

~~~powershell
$payload = @{ text = 'Что такое яблоко?' } | ConvertTo-Json -Compress
$result = Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:8080/api/requests' -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($payload)) -ErrorAction Stop
$requestId = $result.acceptedRequestId
$result | ConvertTo-Json -Depth 8
$requestId
~~~

Для существующего запроса вместо HTTP-вызова задайте $requestId строкой с выбранным UUID.

Сохраните этот UUID отдельно для проверяющего. Он является ожидаемым идентификатором запроса. При ошибке модели сохранённая квитанция принятия остаётся пригодной для шага 6.

## 7. Зарегистрировать квитанцию и экспортировать пакет

В окне C:

~~~powershell
java -cp $step6ClassPath "$step6Package.blockchain.RegisterReceiptCommand" $requestId
if ($LASTEXITCODE -ne 0) { throw 'Регистрация завершилась ошибкой' }
java -cp $step6ClassPath "$step6Package.verification.ExportDisclosureCommand" $requestId 1 $step6Disclosure
if ($LASTEXITCODE -ne 0) { throw 'Экспорт завершился ошибкой' }
Get-Content -Raw $step6Disclosure | ConvertFrom-Json | ConvertTo-Json -Depth 10
~~~

Позиции начинаются с нуля. Позиция 0 — system, позиция 1 — user при пустой настройке developer. При заданной developer-инструкции позиция 1 относится к ней. Выбирайте существующую позицию.

Команда регистрации сохраняет ссылку до ожидания блока. Повторный запуск использует сохранённую ссылку. Для квитанции шага 5 с ещё отсутствующей ссылкой команда найдёт исходную транзакцию по событию реестра в той же сети.

Если появляется Saved transaction belongs to a different chain or registry, используйте исходный реестр или новый принятый запрос для текущего реестра.

Файл экспорта должен иметь новое имя. Для другого сообщения задайте отдельный путь:

~~~powershell
$anotherDisclosure = Join-Path $step6Directory 'disclosure-position-0.json'
java -cp $step6ClassPath "$step6Package.verification.ExportDisclosureCommand" $requestId 0 $anotherDisclosure
~~~

## 8. Проверить пакет

В окне C:

~~~powershell
$expectedRequestId = $requestId
java -cp $step6ClassPath "$step6Package.verification.VerifyDisclosureCommand" $step6Disclosure $expectedRequestId $step6Certificate
$verificationExitCode = $LASTEXITCODE
$verificationExitCode
~~~

Ожидаемый ответ содержит status VALID, checkedAtUtc и explanation. Код выхода — 0. Порог локального подтверждения равен 1.

Для проверки в отдельном окне E подготовьте classpath и задайте публичные настройки заново. Подставьте фактические пути из окна C и сохранённый ожидаемый UUID:

~~~powershell
Set-Location 'D:\Programming\Introduction-to-Blockchain-Technology-Practical-Assignment'
$cp = (Resolve-Path target/classes).Path + ';' + (Get-Content -Raw target/runtime-classpath.txt).Trim()
$app = 'ee.ut.proofofprompt.proof_of_prompt'
$env:PROOF_BLOCKCHAIN_RPC_URL = 'http://127.0.0.1:8545'
$env:PROOF_BLOCKCHAIN_CHAIN_ID = '31337'
$env:PROOF_BLOCKCHAIN_REGISTRY_ADDRESS = '<адрес реестра из пункта 4>'
$env:PROOF_BLOCKCHAIN_CONFIRMATIONS = '1'
$expectedRequestId = '<ожидаемый UUID>'
$packageFile = '<полный путь disclosure.json>'
$certificateFile = '<полный путь receipt-signer-public.pem>'
java -cp $cp "$app.verification.VerifyDisclosureCommand" $packageFile $expectedRequestId $certificateFile
~~~

Этот процесс обращается только к файлам и блокчейн-узлу. Учётные данные PostgreSQL и API-ключ Groq для него не требуются. Проверяющий получает доверенный сертификат, ожидаемый UUID и настройки сети независимо от проверяемого файла.

## 9. Какие файлы подготовлены

| Файл | Назначение |
| --- | --- |
| docs/step6/receipt-registry-parameters.json | Параметр publisher для локального развёртывания |
| src/main/resources/db/step6-blockchain-references.sql | Миграция существующей базы |
| scripts/Prepare-Step6.ps1 | Компиляция, экспорт сертификата и настройки текущей сессии |
| target/runtime-classpath.txt | Список Java-зависимостей |
| target/step6/<запуск>/receipt-signer-public.pem | Публичный сертификат для проверки |
| target/step6/<запуск>/disclosure.json | Пакет раскрытия после экспорта |

Ожидаемый UUID и доверенный адрес реестра сохраните вместе с материалами демонстрации. Пакет содержит текст и секрет выбранного сообщения. Получатель пакета сможет их прочитать.

## 10. Формат и результаты проверки

Формат версии 1 — один JSON-объект в UTF-8. Он содержит packageProtocolVersion, message, proof и плоский signedReceipt. Необязательный blockchainReference содержит chainId, registryAddress и transactionHash.

Проверка охватывает формат, подпись, ожидаемый ID и статус принятия, путь к подписанному корню и число сообщений. Затем проверяются сеть, транзакция регистрации, событие ReceiptRegistered с нужным хешем и подтверждения блока в текущей цепочке.

| Статус | Код выхода | Смысл |
| --- | --- | --- |
| VALID | 0 | Подпись, запрос, сообщение и подтверждённая регистрация согласованы |
| INVALID | 1 | Ошибка формата или обнаруженное несоответствие доказательств |
| PENDING | 2 | Подходящая транзакция ожидает включения или порога подтверждений |
| ERROR | 3 | Проверка не завершена, например отсутствует ссылка, узел недоступен, транзакция неизвестна или завершилась ошибкой |

VALID подтверждает подписанное сервисом принятие запроса с выбранным сообщением. Выполнение запроса моделью и соблюдение инструкции требуют отдельных свидетельств. Локальная история Hardhat зависит от оператора узла.

## 11. Автоматический сквозной тест

В окне C после подготовки настроек можно выполнить:

~~~powershell
.\scripts\Test-PostgresEvidence.ps1 -VerifyBlockchain
~~~

Скрипт создаёт отдельную временную базу, публикует тестовую квитанцию в текущий локальный реестр, перезапускает тестовую базу, экспортирует пакет и проверяет его после остановки этой базы. Основная proof_of_prompt для этого теста не используется. В конце тестовая база удаляется, транзакция остаётся в текущей сети.

## 12. Завершение работы

После демонстрации остановите Java в окне D и Hardhat в окне B. Для остановки кластера, который вы запустили в пункте 1, выполните в окне A:

~~~powershell
& 'C:\Program Files\PostgreSQL\18\bin\pg_ctl.exe' -D 'C:\Program Files\PostgreSQL\18\data' -m fast -w stop
~~~

В окне C уберите пароль приложения из окружения:

~~~powershell
Remove-Item Env:PROOF_DATABASE_PASSWORD -ErrorAction SilentlyContinue
~~~

