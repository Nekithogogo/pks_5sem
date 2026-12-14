# pks-5sem — контрольные работы, 5 семестр

Вариант команды: **«Автосалон»**, основная сущность — **заявка на тест-драйв автомобиля**.

| Работа | Папка |
|---|---|
| КР 1. Консольная информационная система (Java 17, JDBC, PostgreSQL, Apache POI) | [KR1-console](KR1-console) |
| КР 2. Настольное приложение (Java 21, JavaFX 21, FXML, CSS, JDBC к базе КР 1, Docker) | [KR2-javafx](KR2-javafx) |
| КР 3. Backend и веб-клиент (Spring Boot, PostgreSQL, Docker) | [KR3-backend](KR3-backend) |

КР 3 и последующая работа КР 4 (Android) развивают ту же систему
с той же предметной областью и структурой базы данных.

## Как запустить КР 1

Подробная инструкция — в [KR1-console/README.md](KR1-console/README.md). Кратко:

1. Установить JDK 17 или новее, PostgreSQL и IntelliJ IDEA.
2. Выполнить в PostgreSQL `KR1-console/sql/01_create_database.sql`, затем в базе `autosalon` —
   `KR1-console/sql/02_schema_and_data.sql`.
3. Указать пароль пользователя `postgres` в `KR1-console/src/main/resources/db.properties`.
4. Открыть папку `KR1-console` в IntelliJ IDEA и запустить класс `ru.mirea.autosalon.Main`.
