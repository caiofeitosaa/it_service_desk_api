# IT Service Desk API

An IT help desk system: users open tickets, technicians handle them, and administrators manage the team. It ships as a REST API with a simple web interface served by the same application.

> **Status: in development.** Not ready for production yet (see [Limitations](#limitations)).

## Tech stack

- Java 17, Spring Boot 4
- Spring Security with JWT (bearer tokens) and BCrypt password hashing
- Spring Data JPA with MySQL
- Plain HTML, CSS and JavaScript for the web interface (no build step)
- Maven (the wrapper `mvnw.cmd` is included, so Maven does not need to be installed)

## Roles

| Role | What it can do |
|---|---|
| `USER` | Open tickets and follow only their own tickets. |
| `TECHNICIAN` | See every ticket, take a ticket, and change the status of tickets assigned to them. |
| `ADMIN` | Everything a technician can do, plus assign tickets to any technician, change any ticket's status, create users with any role, change roles, disable and delete accounts. |

Every role can change its own name and password, and comment on the tickets it can see.

Anyone who signs up on the login page becomes a `USER`. Only an admin can create technicians and admins, or promote an existing user to one of those roles.

## 1. Requirements

- JDK 17 or newer
- A running MySQL server

## 2. Configure and start the application

Set the environment variables in PowerShell before starting:

```powershell
# Database credentials
$env:DB_USERNAME = "your_mysql_user"
$env:DB_PASSWORD = "your_mysql_password"

# Random secret used to sign login tokens (at least 32 characters, never commit it)
$env:JWT_SECRET = "replace_with_a_random_secret_of_at_least_32_characters"

# First administrator account (see step 3)
$env:ADMIN_EMAIL = "admin@yourcompany.com"
$env:ADMIN_PASSWORD = "a-strong-password"
```

Start the application:

```powershell
.\mvnw.cmd spring-boot:run
```

Open **http://localhost:8080** in your browser.

The database `it_service_desk_api` is created automatically on `localhost:3306` if it does not exist, and Hibernate creates/updates the tables at startup.

## 3. Create the first administrator

Nobody can sign up as an admin from the website, so the first admin is created from the environment variables:

1. Set `ADMIN_EMAIL` and `ADMIN_PASSWORD` (8 to 72 characters) as shown in step 2.
2. Start the application. If no account with that email exists, it is created with the `ADMIN` role and the name "Administrator".
3. Log in at http://localhost:8080 with that email and password.

Good to know:

- This only happens when the account does not exist yet. On later startups the variables are ignored, so changing `ADMIN_PASSWORD` afterwards does **not** change the existing admin's password.
- After the first start you can remove `ADMIN_PASSWORD` from your environment.
- If the variables are not set, no admin is created and the application starts normally.

## 4. Manage technicians and admins (admin only)

The web interface is in Portuguese; the labels below are quoted exactly as they appear on screen.

Admins control who is a technician from the **Usuários** (Users) tab:

1. Log in as an admin and open the **Usuários** tab.
2. Fill in the **Novo usuário** (New user) form: name, email, an initial password (**Senha inicial**, 8 to 72 characters) and the **Perfil** (role):
   - **Técnico** (Technician): can work on tickets.
   - **Administrador** (Administrator): full access, including this tab.
   - **Usuário** (User): a regular account that can only open tickets.
3. Click **Criar usuário** (Create user) and send the email and initial password to the person.

### Promote or demote an existing account

The table next to the form lists every account. To change someone's role, for example to turn a person who signed up as a user into a technician:

1. Find the person in the table.
2. Pick the new role in the **Perfil** selector on their row. It saves immediately and a confirmation message appears.

Good to know:

- The change takes effect on the person's **next request**; they do not need to log in again. Their screen still shows the old menus until they log out and back in, but the server already enforces the new role.
- Your own row shows your role without a selector: admins cannot change their own role. This guarantees there is always at least one admin. To step down, ask another admin to change your role.
- Demoting a technician does not unassign their tickets. Reassign those tickets with **Atribuir** (see [Admins: distributing work](#admins-distributing-work)).

### Disable an account

Use this when someone leaves, or to cut access while keeping their tickets and comments.

1. Find the person in the table and click **Desativar** (Disable) on their row, then confirm.
2. Their login is refused, and tokens they already have stop working on the next request. The row shows "(desativado)".
3. To give access back, click **Reativar** (Re-enable). Their password is unchanged.

Good to know:

- Tickets assigned to the disabled account become unassigned, and those **Em andamento** go back to **Aberto**. Disabled accounts cannot be assigned tickets.
- Your own row has no **Desativar** button: admins cannot disable their own account.

### Delete an account

1. Find the person in the table and click **Excluir** (Delete) on their row.
2. Confirm. The account is removed and its login stops working on the next request, even with a token that has not expired.

Good to know:

- Accounts that **opened tickets or wrote comments cannot be deleted** (the API answers `409`), so the ticket history is never lost. Disable them instead.
- Tickets assigned to the deleted account become unassigned, and those **Em andamento** (In progress) go back to **Aberto** (Open). Closed tickets stay closed.
- Your own row has no **Excluir** button: admins cannot delete their own account.

## 5. Using the system

### Everyone

- **Sign up**: on the home page, open the **Criar conta** (Create account) tab. You are logged in right away as a `USER`.
- **Log in / log out**: use the **Entrar** (Log in) tab and **Sair** (Log out) in the account menu (your name, top right). The session lasts one hour, or until the browser tab is closed. When it expires you are sent back to the login page.
- **Change your name**: in the account menu, click **Alterar nome** (Change name), type the new name and click **Salvar** (Save). Tickets show the new name right away. Your email cannot be changed.
- **Change your password**: in the account menu, click **Alterar senha** (Change password), enter your current password and the new one (8 to 72 characters) and click **Salvar**. Wrong guesses of the current password count against the login rate limit.
- **Comments**: at the bottom of a ticket's details, type in the **Comentários** (Comments) box and click **Comentar** (Comment). The requester, technicians and admins see the same conversation, each message with its author, role and time. Comments cannot be edited or deleted. Use them for details that do not fit the 255-character description.

### Users: opening and following tickets

1. On the **Chamados** (Tickets) tab, click **+ Novo chamado** (New ticket).
2. Enter a title, a description (up to 255 characters each) and a priority: **Baixa** (Low), **Média** (Medium), **Alta** (High) or **Crítica** (Critical).
3. Click **Abrir chamado** (Open ticket). It appears in the list with status **Aberto** (Open).
4. Click a ticket to see its details: status, assigned technician, and the dates it was opened and closed.

Users only see their own tickets.

### Technicians: handling tickets

1. The **Chamados** list shows every ticket. By default the filter shows **Ativos** (active: open and in progress). Use the search box and the status filter to find tickets, and **Atualizar** (Refresh) to load new ones.
2. Click a ticket and choose **Assumir chamado** (Take ticket). You become its technician and the status changes to **Em andamento** (In progress).
3. When the work is done, pick **Fechado** (Closed) in the status field and click **Atualizar status** (Update status). The closing date is recorded.
   A closed ticket can be reopened the same way by choosing **Aberto** or **Em andamento**.

A technician can only change the status of tickets assigned to them.

### Admins: distributing work

In the ticket details an admin can also:

- **Assign** the ticket to any technician or admin with the selector and the **Atribuir** (Assign) button.
- **Change the status** of any ticket, even if it is assigned to someone else.

Closed tickets cannot be assigned. Reopen them first.

## API reference

All routes except sign-up and login require the header `Authorization: Bearer <accessToken>`.

| Method and route | Body | Who can use it |
|---|---|---|
| `POST /auth/register` | `name`, `email`, `password` | Public (always creates a `USER`) |
| `POST /auth/login` | `email`, `password` | Public, returns `accessToken` |
| `POST /admin/users` | `name`, `email`, `password`, `role` | `ADMIN` |
| `GET /admin/users` | none | `ADMIN` |
| `PUT /admin/users/{id}/role` | `role`: `USER`, `TECHNICIAN`, `ADMIN` | `ADMIN` (not on their own account) |
| `PUT /admin/users/{id}/disabled` | `disabled`: `true` or `false` | `ADMIN` (not on their own account) |
| `DELETE /admin/users/{id}` | none, returns `204` | `ADMIN` (not on their own account, nor on accounts with tickets or comments) |
| `PUT /users/me` | `name` (up to 255 characters) | Any logged-in user, on their own account |
| `PUT /users/me/password` | `currentPassword`, `newPassword` (8 to 72 characters), returns `204` | Any logged-in user, on their own account |
| `POST /tickets` | `title`, `description`, `priority` | Any logged-in user |
| `GET /tickets` | none | Users get their own tickets; technicians and admins get all |
| `GET /tickets/{id}` | none | The ticket's requester, technicians, admins |
| `PUT /tickets/{id}/assign` | optional `technicianId` (empty means "assign to me") | `TECHNICIAN`, `ADMIN` (only admins can assign someone else) |
| `PUT /tickets/{id}/status` | `status`: `OPEN`, `IN_PROGRESS`, `CLOSED` | The assigned technician or `ADMIN` |
| `GET /tickets/{id}/comments` | none, oldest first | Whoever can see the ticket |
| `POST /tickets/{id}/comments` | `text` (up to 2000 characters) | Whoever can see the ticket |

Response codes: `400` invalid data, wrong current password, or an admin changing their own role or disabling/deleting their own account, `401` missing/expired token, deleted or disabled account, or wrong credentials, `403` not allowed for your role, `404` not found (also returned when a user asks for someone else's ticket), `409` email already registered, ticket already closed, or deleting an account with ticket history, `429` too many attempts.

## Security

- Passwords are stored only as BCrypt hashes (8 to 72 characters).
- Login tokens are signed JWTs valid for one hour.
- Permissions are checked against the role and status stored in the database on every request, not the role written in the token, so role changes and disabled accounts apply immediately.
- Emails are trimmed and lower-cased, so `Ana@Example.com` and `ana@example.com` are the same account.
- Rate limits per source address: 10 login attempts per minute and 5 sign-ups per hour (HTTP `429` when exceeded). They can be changed in `src/main/resources/application.properties`.
  The counters live in memory, one set per instance. With several instances or a reverse proxy, also apply limits at the proxy and make sure the application receives the real client address.

## Tests

```powershell
.\mvnw.cmd test
```

The tests use an in-memory H2 database and a test-only JWT secret, so they need neither MySQL nor the environment variables above.

## Limitations

- Users cannot change their own email.
- Changing your password does not end sessions already open elsewhere: their tokens stay valid until they expire (at most one hour).
- No automatic change history (status and assignment changes are not logged), notifications or pagination yet.
- Ticket title and description are limited to 255 characters; longer details go in comments (up to 2000 characters each).
