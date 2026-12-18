# Just Java Admin (JJA)

Автоматическая админка для Spring Boot + JPA. Два независимых модуля:

| Модуль | Что делает | Артефакт |
|---|---|---|
| `jja` | REST API: обнаружение Entity, метаданные, CRUD, поиск/фильтры/сортировка, интеграция со Spring Security | `com.reightvoid:jja` |
| `jja-ui` | Готовый Vue 3 + Vite интерфейс, зашитый в jar и раздаваемый на `/admin/` | `com.reightvoid:jja-ui` (тянет `jja`) |

Хочешь только API (свой фронт) — подключай `jja`. Хочешь «подключил — работает» — подключай `jja-ui`.

## Сборка

```bash
mvn clean install                 # оба модуля, Node скачается сам (frontend-maven-plugin)
mvn clean install -Pprebuilt-ui   # без Node: берётся jja-ui/frontend/dist
```

## Подключение

```xml
<dependency>
  <groupId>com.reightvoid</groupId>
  <artifactId>jja-ui</artifactId>   <!-- или jja, если нужен только API -->
  <version>0.0.1-SNAPSHOT</version>
</dependency>
```

Открыть: `http://localhost:8080/admin/`

## Настройка (`application.properties`)

```properties
jja.enabled=true
jja.base-path=/admin             # без завершающего слэша
jja.title=My Shop Admin
jja.default-page-size=25
jja.max-page-size=200

jja.security.mode=external       # external | local | disabled   (по умолчанию external)
jja.security.required-role=ADMIN # только для external; пусто = достаточно любого авторизованного
```

Неизвестное значение `jja.security.mode` останавливает запуск — тихого перехода в небезопасный режим нет.

## Кастомизация

Java API (имеет приоритет):

```java
@Bean
public JjaAdmin jjaAdmin() {
    return JjaAdmin.create()
        .register(Product.class, c -> c
            .name("Products").path("products")
            .listDisplay("id", "name", "price", "category")
            .searchFields("name")
            .listFilters("category", "active")
            .hideFields("internalNotes")
            .readOnlyFields("createdAt"))
        .register(AuditEvent.class, c -> c.readOnly())  // без create/update/delete
        .exclude(PasswordResetToken.class);
}
```

Или аннотацией на любом бине: `@AdminModel(value = Product.class, listDisplay = {"id","name"})`.

## Безопасность

JJA управляет **только своим** доступом (бин `AdminAccessPolicy`). Он не создаёт `SecurityFilterChain`,
`UserDetailsService`, `AuthenticationManager`, `PasswordEncoder` и не трогает `AuthenticationEntryPoint` приложения.

| Режим | Кто решает, пускать ли | Реализация |
|---|---|---|
| `external` (по умолчанию) | Spring Security вашего приложения: нужна аутентификация + роль `required-role` | `SpringSecurityAdminAccessPolicy` |
| `local` | собственные администраторы JJA, не связанные с пользователями приложения | `LocalAdminAccessPolicy` |
| `disabled` | никто — JJA пропускает всё (только разработка/тесты) | `OpenAdminAccessPolicy` |

Свой бин `AdminAccessPolicy` всегда главнее любого режима (`@ConditionalOnMissingBean`, без `@Primary`).

### EXTERNAL

```properties
jja.security.mode=external
jja.security.required-role=ADMIN
```

* Нужен `spring-boot-starter-security` (или свой `AdminAccessPolicy`). Без них приложение **не запустится** с понятным
  сообщением — раньше админка в этом случае молча открывалась всем.
* Разрешите `/admin/**` в своём `SecurityFilterChain` для нужной роли, иначе запрос не дойдёт до JJA.
* 401 — нет аутентификации, 403 — нет роли. Если запрос остановил ваш фильтр (JWT, редирект на логин), ответ даёт ваше
  приложение; UI понимает и это.
* CSRF включён? UI сам шлёт `X-XSRF-TOKEN` из cookie `XSRF-TOKEN` (`CookieCsrfTokenRepository.withHttpOnlyFalse()`).

### LOCAL

```properties
jja.security.mode=local
jja.security.local.storage-path=/var/lib/myapp/jja/local-admins.tsv   # по умолчанию ~/.jja/local-admins.tsv
jja.security.local.initial-admin.username=admin
jja.security.local.initial-admin.password=${JJA_ADMIN_PASSWORD}       # необязательно
jja.security.local.session-timeout=30m
jja.security.local.session-max-age=12h
jja.security.local.max-failed-attempts=5
jja.security.local.lock-duration=5m
```

* Учётные записи лежат в файле (BCrypt-хеши, права `0600`), **не** в базе приложения. Переживают перезапуск; сессии — нет.
* Первый администратор создаётся, пока хранилище пустое. Пароль не задан → генерируется случайный и пишется в
  `initial-admin-password.txt` рядом с хранилищем (в лог попадает только путь). Сменили пароль в UI — файл удаляется.
* Роли: `ADMIN` — всё, `VIEWER` — только чтение.
* Cookie `JJA_SESSION`: `HttpOnly`, `SameSite=Strict`, путь `base-path`, `Secure` на HTTPS. Все изменяющие запросы
  требуют заголовок `X-JJA-CSRF` (UI берёт его из `/auth/status`).
* Защита от перебора: блокировка пары «логин + IP» и, с порогом выше, самого логина → HTTP 429 + `Retry-After`.
  Ответ на неверный логин и неверный пароль одинаков. За прокси включите `server.forward-headers-strategy`,
  иначе все клиенты выглядят как адрес прокси.
* Пароль: 10–72 байта. Пароли и хеши не попадают в логи.
* Своё хранилище — бин `LocalAdminRepository`.

### DISABLED

```properties
jja.security.mode=disabled
```

JJA пишет предупреждение при старте и ничего не проверяет. Правила Spring Security вашего приложения продолжают
действовать — режим их не обходит.

## REST API (`{base-path}/api`)

| Метод | Путь | |
|---|---|---|
| GET | `/info` | заголовок, текущий пользователь, режим |
| GET | `/auth/status` | **без входа**: режим, нужен ли логин, текущая сессия, CSRF-токен (LOCAL) |
| POST | `/auth/login` | только LOCAL, `{"username","password"}` → ставит cookie |
| POST | `/auth/logout` | только LOCAL |
| POST | `/auth/change-password` | только LOCAL, `{"currentPassword","newPassword"}`; завершает все сессии |
| GET | `/models` | список моделей |
| GET | `/models/{m}/meta` | поля, типы, связи, настройки |
| GET | `/models/{m}/records?page&size&sort&dir&q&f.{field}=` | страница записей |
| GET/POST | `/models/{m}/records[/{id}]` | чтение / создание |
| PUT/DELETE | `/models/{m}/records/{id}` | обновление (частичное) / удаление |
| GET | `/models/{m}/options?q&limit` | варианты для выбора связи |

Связь в JSON: `{"id": 3, "label": "Books"}` при чтении, просто `3` (или `[1,2]` для to-many) при записи.
Ошибки: `{"status":400,"message":"...","fieldErrors":{"name":"Required"}}`. 401 — не вошли, 403 — нет прав / неверный CSRF, 429 — слишком много попыток входа.

## Способы запуска

### Embedded (по умолчанию)

Зависимость в приложение — и всё: сущности, API и UI подключаются сами. JJA не меняет безопасность приложения.
Режим выбирается `jja.security.mode` (см. выше).

### Standalone

Отдельное Spring Boot приложение, которое подключается к базе **другого** проекта. Не требует запуска основного
приложения и не использует его авторизацию (по умолчанию режим `local`).

```bash
# сборка (отдельного Maven-модуля нет — профиль в jja-ui)
mvn clean package -Pstandalone -Pprebuilt-ui -DskipTests
# -> jja-ui/target/jja-ui-<version>-standalone.jar

# запуск: JDBC-драйвер и jar с сущностями кладём в каталог и указываем loader.path
java -Dloader.path=/opt/jja/lib -jar jja-ui-1.0.0-standalone.jar \
  --spring.datasource.url=jdbc:postgresql://db:5432/shop \
  --spring.datasource.username=jja \
  --spring.datasource.password=$DB_PASSWORD \
  --jja.standalone.packages-to-scan=com.shop.entity \
  --jja.security.local.storage-path=/var/lib/jja/local-admins.tsv
```

В `/opt/jja/lib`: драйвер БД и **shared entity JAR** — обычный (не repackaged) jar с `@Entity`-классами основного проекта.

Как подключить сущности (в порядке предпочтения):

1. **Shared entity JAR** — сущности вынесены в отдельный артефакт, который собирается и для основного приложения, и для JJA.
   Одна версия кода — одни и те же маппинги. Рекомендуется.
2. **Артефакт проекта** — обычный jar проекта (не fat jar) в `loader.path`. Работает, но тянет лишние классы.
3. `jja.standalone.packages-to-scan` — не способ доставки классов, а указание, **какие пакеты** сканировать; нужен в обоих случаях.

Проверьте совместимость до запуска:

* сущности на `jakarta.persistence` (Spring Boot 3+); `javax.persistence` не заработает;
* Hibernate-специфичные аннотации должны подходить к версии Hibernate в Spring Boot 4 (Hibernate 7);
* все классы, на которые ссылаются сущности (конвертеры, enum, `jakarta.validation`), лежат в `loader.path`;
* по умолчанию `spring.jpa.hibernate.ddl-auto=none` — чужая схема не меняется. Не переключайте на `update`;
* выдайте пользователю БД только нужные права (для просмотра — `SELECT`).

Standalone читает `jja.standalone.packages-to-scan` и в Embedded-режиме тоже (дополнительные пакеты); `@EntityScan`
приложения имеет приоритет.

## Фронтенд-разработка

```bash
cd jja-ui/frontend
npm install
JJA_BACKEND=http://localhost:8080 npm run dev   # прокси /api -> /admin/api
```

## Ограничения текущей версии

* Составные ключи (`@EmbeddedId`, `@IdClass`) пропускаются с предупреждением в логе.
* `@Embedded`, `Map`, `@ElementCollection` — только просмотр.
* Обратная сторона связи (`mappedBy`) — только просмотр.
* Даты с зоной (`Instant`, `OffsetDateTime`...) показываются и принимаются в UTC.
* Если в приложении несколько `PlatformTransactionManager`, нужен один основной (`@Primary`).
* LOCAL: сессии хранятся в памяти одного экземпляра — при нескольких экземплярах за балансировщиком нужен sticky-session.
* LOCAL: администраторы создаются первым запуском и сменой пароля в UI; отдельного экрана управления пользователями пока нет.
