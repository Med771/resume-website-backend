# HTTP API

Роли: **S** студент, **R** рекрутер, **A** админ. «Вход» — любая из трёх ролей с cookie. «Открыто» — cookie не нужна.

Тела запросов — в Swagger (`/swagger-ui.html`). Списки с фильтром почти везде: `POST .../filter` и query `page`, `size`.

## Открыто

| Метод | Путь | Зачем |
|-------|------|--------|
| POST | `/auth/register-student` | регистрация студента, сразу cookie |
| POST | `/auth/register-recruiter` | регистрация рекрутера, сразу cookie |
| POST | `/auth/login` | вход студента или рекрутера, в `username` логин или почта |
| POST | `/auth/forgot-password` | код из 4 цифр на почту; всегда 204 |
| POST | `/auth/reset-password` | новый пароль по коду из письма |
| POST | `/auth/refresh` | новый access по refresh-cookie |
| POST | `/auth/logout` | сбросить cookie |
| GET | `/auth/me` | текущая сессия; почта и телефон учётки; без cookie — 401 |
| PATCH | `/auth/me` | S, R: почта и телефон учётки; почта пишется и в карточку |
| POST | `/auth/admin/login` | вход админа |
| POST | `/auth/admin/refresh` | обновить access админа |
| POST | `/auth/admin/logout` | выход админа |
| POST | `/public/analytics/events` | событие аналитики |
| GET | `/main/status` | 204, сервис жив |
| GET | `/main/photo/{image_path}` | картинка с диска |
| GET | `/swagger-ui.html`, `/v3/api-docs` | документация |

`POST /auth/confirm-email` и `POST /auth/resend-email-confirmation` — только **S** (нужна cookie после регистрации). Код подтверждения почты — 4 цифры.

`POST /auth/forgot-password` всегда **204** и не сообщает, есть ли почта. `POST /auth/reset-password` при неверном или просроченном коде — **400**.

`POST /auth/change-password` — любой вошедший. `GET /auth/admin/me` и `POST /auth/admin/change-password` — **A**.

## Студенты

| Метод | Путь | Кто |
|-------|------|-----|
| GET | `/student/me` | S |
| GET | `/student/career-video` | S, кусок mp4; нет файла и чужая роль — 404 |
| POST | `/admin/career-video` | A, multipart `file`, video/mp4, заменяет ролик |
| PATCH | `/student/me` | S |
| GET | `/student/{id}` | S, R, A |
| POST | `/student/cardsFilter` | S, R, A |
| POST | `/student/filter` | S, R, A |
| POST | `/student/photo/{id}` | S, A, multipart |
| DELETE | `/student/photo/{id}` | S, A |
| POST | `/student` | A |
| PUT | `/student/{id}` | A |
| PATCH | `/student/{id}` | A |
| DELETE | `/student/{id}` | A |
| GET | `/admin/students/{id}/profile-versions` | A, номера версий |
| GET | `/admin/students/{id}/published-snapshot` | A, последняя одобренная анкета; нет версии — 404 |
| POST | `/admin/students/reorder` | A |
| POST | `/admin/students/bulk-visibility` | A |

Карточка с `catalog_visible = false` для студента и рекрутера — 404.

## Заявки и чат

Раздел устарел и заменяется `/recruitment-requests`. Пути живые.

| Метод | Путь | Кто |
|-------|------|-----|
| POST | `/request` | R, A |
| POST | `/request/mine/filter` | S, R |
| GET | `/request/{id}` | A |
| POST | `/request/filter` | A |
| POST | `/request/{id}/student-decision` | S |
| POST | `/request/{id}/tu-decision` | S, R |
| DELETE | `/request/{id}` | A |
| GET | `/chat` | вход |
| GET | `/chat/{chatId}/summary` | вход |
| GET | `/chat/{chatId}/messages` | вход |
| POST | `/chat/{chatId}/messages` | вход |
| POST | `/chat/{chatId}/messages/attachment` | вход, multipart |
| PATCH | `/chat/{chatId}/messages/{messageId}` | вход, своё сообщение |
| POST | `/chat/{chatId}/read` | вход |
| GET | `/chat/{chatId}/context` | A |
| DELETE | `/chat/{chatId}` | A |
| DELETE | `/chat/{chatId}/messages/{messageId}` | A |
| GET | `/profile/communication-readiness` | вход |

Пока переписка не открыта, студент и рекрутер получают только системные сообщения. Правила — в [backend.md](./backend.md).

## Вакансии

Раздел устарел и заменяется `/recruitment-requests`. Создание, лента и отклики сняты. Таблицы остаются. Админ видит все статусы одним списком.

| Метод | Путь | Кто |
|-------|------|-----|
| GET | `/admin/vacancies` | A, все статусы; `page`, `size` |
| GET | `/admin/vacancies/{id}` | A |
| POST | `/admin/vacancies/{id}/approve` | A, только из `PENDING_REVIEW` |
| POST | `/admin/vacancies/{id}/reject` | A, только из `PENDING_REVIEW` |

## Заявки работодателя на студентов

Новый ресурс. Правила — в [architecture/recruitment-requests.md](./architecture/recruitment-requests.md).

| Метод | Путь | Кто |
|-------|------|-----|
| POST | `/recruitment-requests` | R со статусом `APPROVED`, A; сразу `OPEN` |
| POST | `/recruitment-requests/drafts` | R со статусом `APPROVED`, A; неполный `DRAFT` |
| POST | `/recruitment-requests/{id}/publish` | владелец и A, только из `DRAFT` |
| POST | `/recruitment-requests/filter` | S с одобренной анкетой видит открытые в окне публикации; R — только свои, включая черновики; A — все |
| GET | `/recruitment-requests/{id}` | S, R, A по тем же правилам |
| PUT | `/recruitment-requests/{id}` | владелец и A, не из архива |
| POST | `/recruitment-requests/{id}/close` | владелец и A |
| POST | `/recruitment-requests/{id}/archive` | владелец и A |
| POST | `/recruitment-requests/{id}/responses` | S с одобренной анкетой, один раз |
| GET | `/recruitment-requests/{id}/responses` | владелец и A — все; S — свой |
| POST | `/recruitment-requests/{id}/responses/{responseId}/accept` | владелец и A |
| POST | `/recruitment-requests/{id}/responses/{responseId}/reject` | владелец и A |

## Рекрутер и модерация

| Метод | Путь | Кто |
|-------|------|-----|
| GET | `/recruiter/me` | R, A |
| GET | `/recruiter/{id}` | R, A |
| PATCH | `/recruiter/{id}` | R, A |
| POST | `/recruiter/photo/{id}` | R своё, A любое; часть `avatarFile` |
| DELETE | `/recruiter/photo/{id}` | R своё, A любое |
| POST | `/recruiter` | A |
| POST | `/recruiter/filter` | A |
| PUT | `/recruiter/{id}` | A |
| DELETE | `/recruiter/{id}` | A |
| GET | `/admin/account-approvals/students` | A, все студенты и их статус; `hasPortfolio`, `hasExperience`, `hasEducation` |
| GET | `/admin/account-approvals/recruiters` | A, все работодатели и их статус; поиск и сортировка |
| POST | `/admin/account-approvals/recruiters/mail` | A, письмо на почту работодателя; `recruiterIds` или `all=true` |
| POST | `/admin/account-approvals/{userId}/approve` | A |
| POST | `/admin/account-approvals/{userId}/reject` | A |
| POST | `/admin/recruiter-registration-requests/filter` | A |
| POST | `/admin/recruiter-registration-requests/{id}/approve` | A |
| POST | `/admin/recruiter-registration-requests/{id}/reject` | A |

Живая регистрация рекрутера идёт через `POST /auth/register-recruiter`. Всех работодателей со статусами отдаёт `GET /admin/account-approvals/recruiters`. Одобрение и отклонение — `POST /admin/account-approvals/{userId}/approve` и `reject`. Студентов со всеми статусами отдаёт `GET /admin/account-approvals/students`: в строке `hasPortfolio`, `hasExperience`, `hasEducation` — есть ли хотя бы одна запись портфолио, опыта и учёбы. Методы `/admin/recruiter-registration-requests` работают со строками таблицы `recruiter_registration_requests`; текущая форма новые строки туда не добавляет.

Студента без подтверждённой почты админ одобрить не может (400).

## Проекты

| Метод | Путь | Кто |
|-------|------|-----|
| POST | `/projects/filter` | S, R, A |
| GET | `/projects/{id}` | S, R, A |
| POST | `/projects` | A |
| PUT | `/projects/{id}` | A |
| DELETE | `/projects/{id}` | A |
| POST | `/projects/reorder` | A |
| GET | `/projects/{id}/students` | A |
| POST | `/projects/{id}/students` | A |
| DELETE | `/projects/{id}/students` | A |

## Справочники

Один и тот же набор методов.

Чтение (`GET /{id}`, `POST /filter`) — **S, R, A**. Создание, правка, удаление — **A**, кроме опыта, портфолио и учёбы студента: их меняет ещё и **S** (свою карточку).

Города студента: `GET /city/{id}` и `POST /city/filter` без входа. Создание, правка и удаление — **A**. В конце анкеты необязательный `cityId`. Текст `city` ищет город и не создаёт его.

У навыка в конце ответа и запроса необязательные `parentId` и `specialityId`. Специальность только у корня. Пустое поле на `PUT` связь не стирает.

| Ресурс | Создание / правка / удаление |
|--------|------------------------------|
| `/city` | A |
| `/company` | A |
| `/skill` | A |
| `/speciality` | A |
| `/education` | A |
| `/experience` | S, A |
| `/portfolio` | S, A |
| `/institution` | S, A |

Фильтр `/institution/filter` с полем `educationId` доступен только админу.

## Аналитика и файлы админа

| Метод | Путь | Кто |
|-------|------|-----|
| POST | `/admin/analytics/summary` | A |
| POST | `/admin/analytics/entity-population` | A |
| POST | `/admin/analytics/funnel` | A |
| POST | `/admin/analytics/events` | A, страница событий с `payload` |
| GET | `/admin/storage/files` | A |
| POST | `/admin/storage/files` | A, multipart |
| DELETE | `/admin/storage/files/{fileName}` | A |

## WebSocket

Подключение: `/ws`. Топики:

- `/topic/chats/{chatId}`
- `/topic/chats/{chatId}/staff`
- `/topic/users/{userId}/inbox`
