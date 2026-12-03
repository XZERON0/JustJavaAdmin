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
jja.security.required-role=ADMIN # пусто = достаточно любого авторизованного
```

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

* Spring Security в classpath → доступ только авторизованным с ролью `jja.security.required-role` (по умолчанию `ADMIN`). Авторизацию JJA не делает — использует вашу.
* Spring Security нет → API открыт, в лог пишется предупреждение.
* Свои правила (по моделям/операциям): объявите бин `AdminAccessPolicy`.
* CSRF включён в вашем Security? UI сам шлёт `X-XSRF-TOKEN` из cookie `XSRF-TOKEN` — настройте `CookieCsrfTokenRepository.withHttpOnlyFalse()`.
* В Security-конфиге разрешите `/admin/**` для нужной роли, иначе до JJA запрос не дойдёт.

## REST API (`{base-path}/api`)

| Метод | Путь | |
|---|---|---|
| GET | `/info` | заголовок, текущий пользователь |
| GET | `/models` | список моделей |
| GET | `/models/{m}/meta` | поля, типы, связи, настройки |
| GET | `/models/{m}/records?page&size&sort&dir&q&f.{field}=` | страница записей |
| GET/POST | `/models/{m}/records[/{id}]` | чтение / создание |
| PUT/DELETE | `/models/{m}/records/{id}` | обновление (частичное) / удаление |
| GET | `/models/{m}/options?q&limit` | варианты для выбора связи |

Связь в JSON: `{"id": 3, "label": "Books"}` при чтении, просто `3` (или `[1,2]` для to-many) при записи.
Ошибки: `{"status":400,"message":"...","fieldErrors":{"name":"Required"}}`.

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
