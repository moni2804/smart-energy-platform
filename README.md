# DS2026 – Assignment 1 – Energy Management System

## 1. Descrierea proiectului

Energy Management System (EMS) este o aplicație distribuită, construită pe baza unei arhitecturi cu microservicii. Aplicația permite utilizatorilor autentificați să consulte și să gestioneze dispozitive inteligente de măsurare a consumului de energie.

Sistemul folosește modelul de comunicare **Request-Reply** și este containerizat cu Docker. Componentele backend sunt dezvoltate cu Spring Boot, fiecare microserviciu deține propria bază de date MySQL, iar Traefik funcționează ca reverse proxy și API Gateway.

Aplicația are două roluri:
- **ADMIN** – poate gestiona utilizatorii și dispozitivele și poate asocia dispozitive utilizatorilor.
- **CLIENT** – își poate consulta propriile dispozitive asociate.

## 2. Tehnologii și componente

| Componentă | Tehnologii | Responsabilitate |
|---|---|---|
| `frontend` | HTML, CSS, JavaScript, Nginx | Interfața web: autentificare, înregistrare și pagini în funcție de rol |
| `reverse-proxy` | Traefik v3.6 | Punct unic de intrare, rutare HTTP și validarea JWT prin ForwardAuth |
| `auth-service` | Java, Spring Boot 3, Spring Data JPA, JWT, BCrypt | Înregistrare, autentificare, generarea și validarea tokenurilor |
| `user-service` | Java, Spring Boot 3, Spring Data JPA | Operații CRUD pentru utilizatori și sincronizarea datelor de autentificare |
| `device-service` | Java, Spring Boot 3, Spring Data JPA | Operații CRUD pentru dispozitive și asocierea/dezasocierea acestora de utilizatori |
| Baze de date | MySQL 8 | Stocarea separată a datelor pentru autentificare, utilizatori și dispozitive |
| Containerizare | Docker, Docker Compose | Construirea și pornirea componentelor în containere separate |

## 3. Cerințe pentru rulare

Pentru pornirea întregului sistem sunt necesare:
- Docker Desktop sau Docker Engine;
- Docker Compose (pluginul `docker compose`).

Nu este necesară instalarea locală a Java sau Maven pentru rularea prin Docker. Maven și Java sunt folosite în procesul de construire a imaginilor serviciilor.

## 4. Pornirea aplicației

Deschide un terminal în directorul principal al proiectului, acolo unde se află fișierul `docker-compose.yml`, apoi execută:

```bash
docker compose up --build -d
```

La prima pornire, construirea imaginilor poate dura câteva minute, deoarece Maven descarcă dependențele necesare.

Pentru a verifica starea containerelor:

```bash
docker compose ps
```

Pentru a urmări mesajele unui serviciu:

```bash
docker compose logs -f auth-service
```

Poți înlocui `auth-service` cu `user-service`, `device-service`, `reverse-proxy`, `frontend` sau numele unuia dintre containerele bazei de date.

### Adrese și porturi

| Componentă | Adresă / port | Observații |
|---|---|---|
| Aplicația web | [http://localhost](http://localhost) | Punctul de acces pentru utilizatori; traficul este direcționat prin Traefik |
| Traefik Dashboard | [http://localhost:8080](http://localhost:8080) | Interfață de monitorizare, disponibilă pentru dezvoltare |
| `auth-db` | `127.0.0.1:3307` | Port local pentru acces la baza de date de autentificare |
| `user-db` | `127.0.0.1:3308` | Port local pentru acces la baza de date a utilizatorilor |
| `device-db` | `127.0.0.1:3309` | Port local pentru acces la baza de date a dispozitivelor |

**Important:** microserviciile `auth-service`, `user-service` și `device-service` nu publică porturi direct pe calculatorul gazdă. Ele pot fi accesate de celelalte containere prin rețeaua Docker `shared-network`, iar cererile externe către API trec prin Traefik, pe portul 80. Prin urmare, adresele directe precum `http://localhost:8081`, `http://localhost:8082` și `http://localhost:8083` nu sunt puncte de acces publicate.

Porturile bazelor de date sunt legate de `127.0.0.1`, astfel încât să nu fie expuse pe toate interfețele de rețea ale calculatorului. Porturile 3307–3309 evită conflictul cu o instalare MySQL locală care folosește portul 3306.

### Oprirea aplicației

Pentru oprirea containerelor:

```bash
docker compose down
```

Comanda păstrează volumele Docker și, implicit, datele din bazele de date.

Pentru ștergerea containerelor și a volumelor asociate bazelor de date:

```bash
docker compose down -v
```

**Atenție:** opțiunea `-v` șterge datele persistente. La următoarea pornire, volumele vor fi create din nou, iar scripturile SQL de inițializare vor fi executate pentru bazele de date goale.

## 5. Conturi demonstrative

La prima pornire, serviciile creează automat conturile demonstrative dacă baza de date corespunzătoare nu conține deja înregistrări.

| Utilizator | Parolă | Rol | Permisiuni |
|---|---|---|---|
| `admin` | `admin123` | `ADMIN` | Gestionarea utilizatorilor și dispozitivelor; asocierea dispozitivelor |
| `client` | `client123` | `CLIENT` | Vizualizarea dispozitivelor asociate propriului cont |

Un utilizator nou se poate înregistra și din pagina de autentificare, folosind opțiunea de creare a unui cont de client. Înregistrarea publică creează un cont cu rolul `CLIENT`.

## 6. Arhitectura sistemului

![Diagrama de deployment](docs/deployment-diagram.png)

Diagrama poate fi modificată din sursa PlantUML: `docs/deployment-diagram.puml`. Este disponibilă și reprezentarea Graphviz în `docs/deployment-diagram.dot`.

### Componente și comunicare

- Browserul comunică prin HTTP cu Traefik, care ascultă pe portul 80.
- Traefik direcționează cererile pentru interfața web către containerul `frontend` (Nginx).
- Cererile de autentificare și înregistrare sunt direcționate către `auth-service`.
- Cererile către `/api/users` sunt direcționate către `user-service`.
- Cererile către `/api/devices` sunt direcționate către `device-service`.
- Fiecare microserviciu comunică cu propria bază de date MySQL.
- Comunicarea dintre microservicii se realizează prin REST, în interiorul rețelei Docker `shared-network`.

### Fluxul de autentificare și autorizare

1. Utilizatorul trimite datele de autentificare prin `POST /auth/login`.
2. `auth-service` verifică parola folosind hash-ul BCrypt stocat în `auth_db`.
3. Dacă datele sunt corecte, serviciul generează un JWT. Tokenul conține identificatorul utilizatorului și informații precum rolul și numele de utilizator. Durata de valabilitate configurată este de o oră.
4. Frontend-ul transmite tokenul în antetul `Authorization: Bearer <token>` pentru cererile protejate.
5. Înainte de a trimite o cerere către un API protejat, Traefik apelează endpoint-ul intern `auth-service/auth/validate`, prin middleware-ul ForwardAuth.
6. `auth-service` verifică semnătura, expirarea tokenului și permisiunile rolului. Un token invalid sau expirat este respins, iar un utilizator fără permisiunile necesare nu primește acces.
7. Dacă validarea reușește, Traefik transmite cererea către microserviciul corespunzător și transmite antetele de identitate returnate de serviciul de autentificare: `X-User-Id`, `X-User-Role` și `X-Username`.

Regulile de acces la nivelul gateway-ului sunt:
- `ADMIN` – acces la operațiile administrative ale API-urilor;
- `CLIENT` – acces la `GET /api/devices/my`, pentru consultarea propriilor dispozitive.

Endpoint-ul de validare și endpoint-urile interne ale microserviciilor nu sunt publicate ca rute externe în configurația Traefik. Ele sunt destinate comunicării interne în rețeaua Docker.

## 7. Comunicarea și sincronizarea microserviciilor

Fiecare microserviciu își gestionează propriile date și propria bază de date:

- `auth-service` gestionează datele de autentificare și rolurile;
- `user-service` gestionează profilurile utilizatorilor;
- `device-service` gestionează dispozitivele și asocierea acestora cu utilizatorii.

Pentru operațiile care implică mai multe servicii sunt folosite apeluri REST sincrone:

- **Crearea unui utilizator de către administrator:** `user-service` salvează profilul și solicită apoi crearea datelor de autentificare în `auth-service`. Dacă operația secundară eșuează, serviciul încearcă să anuleze modificarea inițială.
- **Înregistrarea unui client:** `auth-service` creează datele de autentificare și solicită apoi crearea profilului în `user-service`. Dacă profilul nu poate fi creat, serviciul încearcă să anuleze crearea contului.
- **Actualizarea unui utilizator:** datele de autentificare (nume de utilizator, rol și, opțional, parolă) sunt actualizate în `auth-service`, apoi este actualizat profilul în `user-service`.
- **Ștergerea unui utilizator:** dispozitivele asociate sunt dezasociate, datele de autentificare sunt șterse, apoi este șters profilul utilizatorului.
- **Asocierea unui dispozitiv:** `device-service` verifică prin `user-service` dacă utilizatorul există înainte de a asocia dispozitivul.

Identificatorul UUID al utilizatorului este comun între înregistrarea din `auth_db.credentials`, profilul din `user_db.users` și câmpul `device_db.devices.user_id`.

Aceste apeluri sunt sincrone și includ logică de compensare în anumite operații. Ele nu reprezintă o tranzacție distribuită atomică între cele trei baze de date.

## 8. API REST

Rutele de mai jos sunt expuse prin Traefik, cu excepția endpoint-urilor interne. Accesul este controlat de autentificare și rol.

### Auth Service

| Metodă | Rută | Acces | Descriere |
|---|---|---|---|
| `POST` | `/auth/login` | Public | Autentifică utilizatorul și returnează JWT și datele contului |
| `POST` | `/auth/register` | Public | Creează un cont de client și profilul asociat |

Endpoint-ul `GET /auth/validate` este folosit de Traefik prin ForwardAuth și nu este destinat apelării directe din frontend.

### User Service

| Metodă | Rută | Acces | Descriere |
|---|---|---|---|
| `GET` | `/api/users` | ADMIN | Returnează lista utilizatorilor |
| `GET` | `/api/users/{id}` | ADMIN | Returnează utilizatorul cu identificatorul specificat |
| `POST` | `/api/users` | ADMIN | Creează un utilizator și datele de autentificare aferente |
| `PUT` | `/api/users/{id}` | ADMIN | Actualizează datele unui utilizator |
| `DELETE` | `/api/users/{id}` | ADMIN | Șterge utilizatorul și gestionează datele asociate în celelalte servicii |

### Device Service

| Metodă | Rută | Acces | Descriere |
|---|---|---|---|
| `GET` | `/api/devices` | ADMIN | Returnează lista dispozitivelor |
| `GET` | `/api/devices/{id}` | ADMIN | Returnează un dispozitiv după identificator |
| `GET` | `/api/devices/user/{userId}` | ADMIN | Returnează dispozitivele unui utilizator |
| `POST` | `/api/devices` | ADMIN | Creează un dispozitiv |
| `PUT` | `/api/devices/{id}` | ADMIN | Actualizează un dispozitiv |
| `DELETE` | `/api/devices/{id}` | ADMIN | Șterge un dispozitiv |
| `PUT` | `/api/devices/{id}/assign/{userId}` | ADMIN | Asociază dispozitivul unui utilizator |
| `PUT` | `/api/devices/{id}/unassign` | ADMIN | Elimină asocierea dispozitivului |
| `GET` | `/api/devices/my` | CLIENT | Returnează dispozitivele utilizatorului autentificat |

### Documentația OpenAPI / Swagger

Proiectul include dependența Springdoc OpenAPI în cele trei microservicii. Totuși, porturile microserviciilor nu sunt publicate pe host, iar configurația Traefik nu expune rutele Swagger ca endpoint-uri publice. Pentru a accesa interfețele Swagger în timpul dezvoltării, serviciul respectiv trebuie pornit separat sau trebuie configurată temporar o rută/expunere locală dedicată. Nu folosi expunerea directă a microserviciilor într-un mediu de producție.

## 9. Baze de date și inițializare

Sistemul folosește trei containere MySQL 8, fiecare cu propriul volum persistent și propriul script SQL de inițializare:

| Container | Bază de date | Script SQL | Volum Docker |
|---|---|---|---|
| `auth-db` | `auth_db` | `db/auth-init.sql` | `auth_db_data` |
| `user-db` | `user_db` | `db/user-init.sql` | `user_db_data` |
| `device-db` | `device_db` | `db/device-init.sql` | `device_db_data` |

Fiecare script este montat în container la calea `/docker-entrypoint-initdb.d/init.sql`, cu permisiune read-only (`:ro`). Numele `init.sql` din interiorul containerului este doar numele destinației montării; fișierele sursă de pe calculator sunt cele trei scripturi separate menționate în tabel.

Structura principală a tabelelor este:

- `auth_db.credentials` – `id`, `username`, `password_hash`, `role`;
- `user_db.users` – `id`, `username`, `name`, `email`, `address`, `age`, `role`;
- `device_db.devices` – `id`, `name`, `description`, `manufacturer`, `max_consumption`, `user_id`.

Hibernate este configurat cu `ddl-auto=update`, astfel încât să actualizeze schema entităților la pornirea aplicațiilor. Datele demonstrative sunt adăugate de clasele `DataSeeder` ale microserviciilor atunci când tabelele respective sunt goale. Parolele conturilor demonstrative sunt stocate sub formă de hash BCrypt, nu în clar în scripturile SQL.

## 10. Structura proiectului

```text
.
├── auth-service/          # Autentificare, JWT și validare ForwardAuth
├── user-service/          # Gestionarea utilizatorilor
├── device-service/        # Gestionarea dispozitivelor și asocierea cu utilizatorii
├── frontend/              # Interfața web (HTML, CSS, JavaScript și Nginx)
├── db/
│   ├── auth-init.sql      # Inițializarea bazei auth_db
│   ├── user-init.sql      # Inițializarea bazei user_db
│   └── device-init.sql    # Inițializarea bazei device_db
├── docs/
│   ├── deployment-diagram.png
│   ├── deployment-diagram.puml
│   └── deployment-diagram.dot
├── dynamic/
│   └── path.yml           # Rutarea dinamică Traefik și middleware-ul ForwardAuth
├── docker-compose.yml     # Definirea containerelor, rețelei și volumelor
└── traefik.yml            # Configurația principală Traefik
```

Fiecare microserviciu backend este organizat pe straturi, folosind controllere, servicii, repository-uri, entități și DTO-uri. Tratarea erorilor API este centralizată prin clase `@RestControllerAdvice`.

## 11. Note de configurare și securitate

- Traefik folosește imaginea `traefik:v3.6`.
- Cheia `JWT_SECRET` din `docker-compose.yml` este una demonstrativă și trebuie înlocuită înainte de orice utilizare reală.
- Dashboard-ul Traefik este configurat pentru dezvoltare (`api.insecure=true`). Nu utiliza această configurare într-un mediu de producție.
- Parolele MySQL din fișierul Compose sunt configurate pentru laborator. Pentru un mediu real, folosește secrete și parole puternice.
- Microserviciile comunică între ele prin numele serviciilor Docker și porturile interne, nu prin `localhost`.
- Nu publica porturile microserviciilor direct pe host dacă vrei ca Traefik să rămână singurul punct de intrare pentru API.

## 12. Predarea proiectului

Înainte de predare:
1. Verifică pornirea containerelor cu `docker compose ps`.
2. Verifică funcționalitatea aplicației prin [http://localhost](http://localhost).
3. Verifică autentificarea pentru ambele roluri și operațiile permise fiecăruia.
4. Verifică faptul că serviciile backend nu sunt accesibile direct prin porturi publicate pe host.
5. Trimite codul sursă în repository-ul GitLab cu denumirea cerută în enunț: `DS2026_Group_LastName_FirstName_Assignment_Number`.
6. Acordă acces utilizatorului/grupului `utcn_dsrl`, conform instrucțiunilor de predare.
