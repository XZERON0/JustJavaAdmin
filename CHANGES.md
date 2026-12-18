# CHANGES

## Security refactoring (по роадмапу «Security Refactoring Roadmap»)

Статус сборки: **код не компилировался и тесты не запускались целиком** — в среде, где делалась правка, нет доступа к
Maven Central. Что проверено, а что нет — в разделе «Проверка» внизу. Перед коммитом выполните `mvn clean verify`.

### Главное

* Три режима авторизации: `jja.security.mode = external | local | disabled` (по умолчанию `external`).
* Выбор `AdminAccessPolicy` теперь зависит от режима, а не от наличия Spring Security в classpath.
* Собственная локальная авторизация (LOCAL), не связанная с пользователями приложения.
* UI знает про все режимы: экран входа, 401/403/429, истечение сессии, смена пароля.
* Подготовка Standalone: профиль `-Pstandalone`, `jja.standalone.packages-to-scan`.

### ⚠ Несовместимые изменения

1. **EXTERNAL без Spring Security больше не открывает админку.** Раньше при отсутствии Spring Security API молча
   становился открытым (только предупреждение в логе). Теперь приложение не запускается с сообщением, что делать.
   Миграция: добавить `spring-boot-starter-security`, или объявить свой `AdminAccessPolicy`, или явно
   `jja.security.mode=disabled`.
2. `JjaProperties.Security.getMode()` возвращает enum `JjaProperties.Mode`, а не `String`
   (значения в `application.properties` прежние, регистр не важен). Неизвестное или пустое значение останавливает запуск.
3. `InfoResponse` получил третье поле `mode` (старый конструктор `(title, user)` сохранён). JSON `/info` расширен.
4. `jja` теперь напрямую зависит от `spring-security-crypto` (BCrypt). Это только библиотека хеширования — она ничего не
   регистрирует в приложении. `spring-security-core` остаётся `optional`.

### Добавлено

**Конфигурация** (`JjaProperties`)
* `enum Mode { EXTERNAL, LOCAL, DISABLED }`, `security.mode`, `security.required-role` (прежний).
* `security.local.*`: `storage-path`, `session-timeout` (30m), `session-max-age` (12h), `max-failed-attempts` (5),
  `lock-duration` (5m), `bcrypt-strength` (12), `cookie-name`, `cookie-secure`, `initial-admin.username/password`.

**Автоконфигурация**
* `JjaSecurityConfiguration` — отдельные вложенные конфигурации `ExternalMode` / `LocalMode` / `DisabledMode`
  (`@ConditionalOnProperty`). Блок Security убран из `JjaAutoConfiguration`.
* Каждая политика с `@ConditionalOnMissingBean(AdminAccessPolicy.class)`, без `@Primary` — свой бин всегда главнее.
* Ничего глобального: нет `SecurityFilterChain`, `UserDetailsService`, `AuthenticationManager`, `PasswordEncoder`-бина,
  `AuthenticationEntryPoint`.
* `DISABLED`: предупреждение при старте; правила Spring Security приложения не затрагиваются.
* `AdminAccessPolicy` — контракт не менялся.

**LOCAL authentication** (`com.reightvoid.jja.security.local`)
* `LocalAdmin` (BCrypt-хеш, роль `ADMIN`/`VIEWER`, `toString` без хеша), `LocalAdminRepository`,
  `FileLocalAdminRepository` (файл `0600`, атомарная запись, откат при ошибке записи, падение на битом файле).
* `LocalAdminService` — создание, смена пароля, валидация (логин 3–64 символа, пароль 10–72 байта).
* `LocalAuthenticationService` — вход, сессии в памяти (токен 256 бит, хранится только SHA-256), idle- и абсолютный
  таймаут, выход, завершение всех сессий пользователя; одинаковый ответ и время для «нет такого логина» / «не тот пароль».
* `LoginAttemptTracker` — блокировка пары «логин+IP» и (с порогом ×4) самого логина; HTTP 429 + `Retry-After`.
* `LocalAdminBootstrap` — первый администратор. Пароль из конфигурации или сгенерированный в файл
  `initial-admin-password.txt` (`0600`); в лог пароль не попадает; файл удаляется после смены пароля.
* `LocalSessionCookies` — `HttpOnly`, `SameSite=Strict`, `Path=base-path`, `Secure` по HTTPS.
* `LocalAdminAccessPolicy` — нужна сессия; `VIEWER` только читает; любая запись требует заголовок `X-JJA-CSRF`.

**API**
* `AdminAuthController`: `GET /auth/status` (открыт, работает во всех режимах), `POST /auth/login`,
  `POST /auth/logout`, `POST /auth/change-password` (три последних — только LOCAL, иначе 404).
* Вход принимает только `application/json` (кросс-сайтовая форма получит 415).
* `AdminExceptionHandler` обслуживает и новый контроллер; добавлен ответ 429. Остаётся MVC-обработчиком JJA —
  ошибки внутри Security Filter Chain приложения он не видит (описано в Javadoc).

**UI** (`jja-ui/frontend`)
* `Login.vue`, `Account.vue` (смена пароля), выход, строка «Authorization is disabled» в режиме DISABLED.
* Перед загрузкой данных UI спрашивает `/auth/status` и сам выбирает сценарий.
* 401 в LOCAL → возврат на экран входа с сообщением; в EXTERNAL → прежний баннер.
* Ответ, где вместо JSON пришёл редирект/HTML от защиты приложения, считается «не вошли».
* `VIEWER` не видит кнопки New/Edit/Delete.
* CSRF: `X-JJA-CSRF` (LOCAL) и прежний `X-XSRF-TOKEN` (EXTERNAL).

**Standalone**
* `jja.standalone.packages-to-scan` — пакеты с `@Entity` (`JjaEntityPackagesRegistrar`).
* `JjaStandaloneApplication` (в `jja-ui`, намеренно не `@SpringBootApplication`, чтобы не подхватываться сканированием
  чужого приложения) + Maven-профиль `standalone` → `jja-ui-<ver>-standalone.jar` (layout ZIP, `loader.path`).
* Значения по умолчанию: `mode=local`, `ddl-auto=none`, `open-in-view=false`.
* Новых Maven-модулей нет.

**Документация**: README — режимы, LOCAL, DISABLED, Embedded, Standalone, способы подключения сущностей и чек-лист
совместимости, новые эндпоинты и ограничения.

**Тесты** (`jja/src/test`)
* `SpringSecurityAdminAccessPolicyTest` — 401/403/ALLOW для EXTERNAL.
* `JjaSecurityConfigurationTest` — выбор политики по режимам, приоритет пользовательского бина во всех режимах,
  отсутствие глобальных security-бинов, падение на неизвестном/пустом режиме и на EXTERNAL без Spring Security,
  предупреждение DISABLED.
* `LocalAuthenticationServiceTest` — вход, неверный пароль, хеш в файле, переживание перезапуска, блокировка,
  таймауты, смена пароля, валидация.
* `LocalAdminAccessPolicyTest` — 401/403, CSRF, роль VIEWER.
* `AdminSecurityApiTest` (standalone MockMvc) — 401/403/429, cookie, CSRF, logout, смена пароля, 415, 404 вне LOCAL,
  DISABLED.

### Не менялось
Модули `jja`/`jja-ui`, контроллер `AdminController` (кроме поля `mode` в `/info`), `AdminRegistry`, `JjaAdmin`,
CRUD/metadata-сервисы, поиск `JpaEntityDiscovery`, кастомизация.

### Проверка

Сделано:
* Ядро LOCAL (`FileLocalAdminRepository`, `LocalAdminService`, `LoginAttemptTracker`, `LocalAuthenticationService`,
  `LocalAdminBootstrap`) скомпилировано с заглушками внешних библиотек и прогнано отдельным сценарием: вход, неверный
  пароль, одинаковые ответы для неизвестного/неверного, блокировка и её истечение, idle/абсолютный таймаут, выход,
  роли, переживание «перезапуска», пароль/хеш в файле, валидация, битый файл — всё прошло (подмена BCrypt заглушкой,
  реальный BCrypt в тестах).
* Остальные исходники прошли разбор javac: синтаксических ошибок нет (остались только ошибки «нет библиотеки»).
* Фронтенд собран (`npm ci && npm run build`, Vite 7) без ошибок.

Не сделано / проверьте сами:
* `mvn clean verify` — не запускался; Spring-зависимые классы и все JUnit-тесты не выполнялись. Возможны мелкие правки
  под Spring Boot 4.1: имена пакетов `FilteredClassLoader`, `OutputCaptureExtension`, `AutoConfigurationPackages`.
* Regression с реальной БД (обнаружение Entity, metadata, CRUD, фильтры, кастомные модели) — **тестов не добавлено**:
  в проекте их не было, а настраивать H2 и test-слайсы Boot 4 вслепую рискованно. Код CRUD/metadata не менялся.
* Standalone не проверялся на реальном shared entity JAR, драйвере и БД (профиль `-Pstandalone`, `loader.path`,
  `packages-to-scan`).
* UI в браузере вручную не прогонялся.
* Сессии LOCAL хранятся в памяти — несколько экземпляров требуют sticky-session.
* `frontend/dist` пересобран, но в git игнорируется; собирайте через `mvn clean install` (или `-Pprebuilt-ui` после
  `npm run build`).

### Соответствие этапам роадмапа

| Этап | Статус |
|---|---|
| 1 `JjaProperties` | сделано |
| 2 выбор `AdminAccessPolicy` | сделано |
| 3 интеграция со Spring Security | сделано: без собственных фильтров; fail-closed |
| 4 LOCAL | сделано |
| 5 401/403 в API | сделано (+429) |
| 6 UI | сделано, вручную не проверено |
| 7 Standalone | подготовлено, не проверено на реальных сущностях |
| 8 Embedded | совместимость сохранена; см. несовместимое изменение №1 |
| 9 Regression / Security tests | Security-тесты написаны, не запускались; regression с БД не добавлен |
| 10 README | сделано |
