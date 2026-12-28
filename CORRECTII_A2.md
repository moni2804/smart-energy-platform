c# Corecții pentru Assignment 2

## Modificări aplicate

1. **Agregare pe ora locală a României** – `MeasurementConsumer` parsează timestamp-ul ISO-8601 cu offset folosind `OffsetDateTime`, apoi îl convertește în `Europe/Bucharest` înainte de calcularea bucket-ului orar. Astfel, orele din grafic corespund zilei calendaristice selectate, inclusiv schimbările de oră de vară/iarnă.
2. **Simulator desktop standalone** – adăugat `device-simulator-desktop/simulator_gui.py`, o aplicație Tkinter separată de Docker. Permite configurarea conexiunii RabbitMQ, introducerea ID-ului dispozitivului și a utilizatorului (opțional), pornire/oprire și vizualizarea mesajelor publicate. Intervalul implicit este 600 secunde.
3. **Model de consum realist** – simulatorul desktop alege un base load aleator la pornire și aplică factori de consum mai mici noaptea și mai mari seara. Și simulatorul Docker folosește acum o bază aleatoare per dispozitiv.
4. **Documentație** – README-ul descrie ambele variante de simulator, instrucțiunile de rulare desktop, porturile reale ale bazelor de date, dump-urile și corectarea fusului orar.
5. **Diagramă de deployment** – sursele PlantUML și Graphviz și imaginea PNG au fost actualizate pentru a reprezenta simulatorul desktop în afara hostului Docker.
6. **Curățenie** – eliminată proprietatea duplicată `spring.jpa.open-in-view=false`.

## Verificări efectuate local

- `python -m py_compile` pentru ambele simulatoare: PASS.
- Parsarea `docker-compose.yml` cu PyYAML: PASS.
- Generarea `docs/deployment-diagram.png` cu Graphviz: PASS.

## Verificări care trebuie rulate pe calculatorul de dezvoltare

În acest mediu nu au fost disponibile Docker și Maven, deci nu s-a putut confirma pornirea containerelor, compilarea Spring Boot sau fluxul complet RabbitMQ/DB. După extragerea arhivei:

```powershell
docker compose config
docker compose up --build -d
docker compose ps
docker compose logs -f rabbitmq monitoring-service device-simulator
```

Pentru testarea GUI fără dublarea măsurătorilor:

```powershell
docker compose stop device-simulator
py -m pip install -r device-simulator-desktop\requirements.txt
py device-simulator-desktop\simulator_gui.py
```

Introdu un UUID de dispozitiv existent, setează intervalul la 10 secunde pentru test și verifică mesajele în fereastră și în logurile Monitoring Service.

**Atenție:** fișierele `db/*-init.sql` sunt scripturi de inițializare, nu exporturi ale datelor reale din containere. Comenzile pentru generarea dump-urilor bazei de date active sunt documentate în README și trebuie executate înainte de predare.
