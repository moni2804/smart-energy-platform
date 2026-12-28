# Corecții pentru Assignment 3

Modificările aliniază proiectul la cerințele din `a3.pdf`.

## Erori de funcționare corectate

1. **Portul serviciului de suport** – `customer-support-service` nu avea `application.properties`, deci pornea pe 8080, în timp ce Traefik trimitea `/ws` pe 8085. Chat-ul și notificările WebSocket nu puteau funcționa. Adăugat `server.port=8085` și configurarea RabbitMQ.
2. **`docker-stack.yml` invalid pentru Swarm** – `depends_on` cu `condition:` nu este acceptat de `docker stack deploy` (schema v3), porturile `127.0.0.1:x:y` nu sunt suportate în Swarm, iar bind-mount-urile relative au fost înlocuite cu **Swarm configs**. Politica de restart este `any`, ca serviciile să repornească până când bazele de date/RabbitMQ sunt gata.
3. **Notificările ajungeau la toți utilizatorii** – alerta unui client era trimisă tuturor sesiunilor. Acum ajunge doar la proprietarul dispozitivului și la administratori.
4. **Regula de supraconsum** – se compara o singură măsurătoare de 10 minute cu maximul. Acum se compară **totalul orar** (ca în A2), cu o singură alertă pe dispozitiv și oră.

## Cerințe A3 adăugate / completate

5. **AI-driven customer support (1p)** – lipsea. Adăugat `AiAssistant` (Google Gemini): dacă nicio regulă nu se potrivește, răspunde LLM-ul, iar răspunsul apare în chat. Cheia se dă prin `GEMINI_API_KEY`.
6. **Rule-based chatbot** – mutat într-o clasă separată (`RuleEngine`), 15 reguli, potrivire fără diacritice.
7. **Chat client ↔ admin** – mesajul clientului ajunge mereu la administratori cu ID-ul utilizatorului (cerința „forwarded to the administrator, together with the user identifier”), iar răspunsul automat este afișat și adminului. Frontend-ul afișează și mesajele proprii, distinge răspunsurile regulă/AI/admin și se reconectează automat.
8. **Replici Swarm** – `monitoring-service` este acum un singur serviciu cu `replicas: 3`; fiecare task își alege coada `monitoring.ingest.{{.Task.Slot}}`. `customer-support-service` rulează cu 2 replici, sincronizate prin exchange-ul fanout `ems.chat.relay`. Load balancer-ul rămâne cu o singură replică (single consumer).
9. **Load balancing** – round-robin înlocuit cu **consistent hashing pe `device_id`** (inel cu noduri virtuale): toate măsurătorile unui dispozitiv ajung la aceeași replică, deci agregarea orară nu mai are condiții de cursă între replici și ordinea pe dispozitiv se păstrează.
10. **Diagramă de deployment** – refăcută ca diagramă UML de deployment pentru Swarm (noduri, containere ×replici, cozi, API extern Gemini).
11. **README** – secțiune A3 rescrisă: tabel cerință → implementare, fluxuri, Swarm, scalare, AI, scenariu de demo, securitate.

## De verificat pe calculatorul tău

În mediul folosit pentru corectare nu există Docker și Maven, deci compilarea Spring Boot și pornirea stack-ului nu au putut fi rulate. Am verificat: sintaxa Java (fără dependențe), sintaxa JavaScript, YAML-ul fișierelor Docker, distribuția consistent hashing (Python) și randarea diagramei.

```bash
docker compose build
docker swarm init
docker stack deploy -c docker-stack.yml ems
docker stack services ems
```

## Actualizare: mai multe simulatoare

Diagrama din A3 cere „Client 1 … Client N – Device Simulator”. `device-simulator` rulează acum cu 3 replici în Swarm (2 în Compose). Fiecare instanță simulează doar partiția ei de dispozitive (`md5(device_id) mod N`), deci nu există măsurători duplicate. Indexul vine din `{{.Task.Slot}}` (`SIMULATOR_INDEX`), iar `SIMULATOR_COUNT` trebuie să fie egal cu `deploy.replicas`. Istoricul demo de 24 h se generează o singură dată per dispozitiv, chiar dacă se schimbă numărul de simulatoare.
