# Регистрация студента по почте

Студент регистрируется и сразу после формы уже залогинен, затем подтверждает почту кодом из 4 цифр. Рекрутер регистрируется анкетой компании, телефон в ней — контакт.

Cookie и CORS: [frontend.md](./frontend.md).

## Шаги

1. Форма → `POST /auth/register-student` с `credentials: 'include'`.
2. Ответ **204**, в ответе cookie `ACCESS_TOKEN` и `REFRESH_TOKEN`.
3. На email уходит 4 цифры.
4. `POST /auth/confirm-email` с телом `{ "code": "1234" }`.
5. Если письма нет — `POST /auth/resend-email-confirmation`.
6. Анкету заполняют после: `PATCH /student/me`, `/experience`, `/institution`, `/portfolio`.
7. Админ одобряет аккаунт. Пока `emailVerified` ложь, approve студента вернёт **400**.

Если письмо не ушло, аккаунт всё равно создан (кроме случая, когда отправка обязательна и `app.mail.allow-dev-confirm` выключен). Покажите кнопку «отправить код снова».

## `POST /auth/register-student`

| Поле | Обязательно |
|------|-------------|
| `username` | да, 3–64 символа: латиница, цифры, `_` |
| `password`, `passwordConfirm` | да, должны совпасть. Длина и «буква + цифра» — `app.registration` |
| `email` | да, сюда уйдёт код |
| `phoneNumber` | да, контакт без бота: `+` и 7–15 цифр |
| `firstName`, `lastName`, `middleName`, `city` | нет. `lastName` — фамилия, `middleName` — отчество |

**400** — пароли, занятый логин, занятая почта, слабый пароль. **429** — слишком много регистраций с одного IP. Если прошлая регистрация с этой почтой так и не подтвердила код и студент ещё в `REGISTRATION`, повторная регистрация удаляет старый аккаунт и проходит. `POST /auth/check-email` такую почту считает свободной.

## Код

Оба вызова только для роли `STUDENT` и только с cookie. Без сессии — **401**.

`POST /auth/confirm-email`: ровно 4 цифры, ответ **204**. Повторный верный вызов, если почта уже подтверждена, тоже **204**.

`POST /auth/resend-email-confirmation`: тела нет, **204**. Если почта уже подтверждена — **400**.

Код живёт около 15 минут. Неверный или просроченный — **400**. Слишком частые попытки и повторные письма — **429**.

## `GET /auth/me`

Поля: `id`, `username`, `role`, `accountStatus`, `emailVerified`, `hintsDisabled`.

После регистрации: cookie есть, `emailVerified: false`, `accountStatus: REGISTRATION`. После кода почта подтверждена, статус остаётся `REGISTRATION`, пока студент не начнёт анкету. Правка переводит в `IN_REVISION`. Кнопка `POST /student/me/submit-for-review` ставит `PENDING_APPROVAL`.

Пока `role === "STUDENT"` и `emailVerified === false`, покажите экран ввода кода.

## Анкета

`PATCH /student/me` принимает `middleName` и `gender` (`MALE`, `FEMALE` или `null`). `null` в PATCH значит «не менять». Курс: `FIRST` … `FIFTH` (1–5).

Фото: `POST /student/photo/{id}`. Отдельного `/student/me/photo` нет.

Список студентов у админа: `GET /admin/account-approvals/students`. В строке есть `emailVerified`.
