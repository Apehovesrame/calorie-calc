-- Выполните в pgAdmin 4 (Query Tool на базе postgres) перед первым запуском сервера,
-- если база данных calorie_calc ещё не создана:
CREATE DATABASE calorie_calc
    WITH
    OWNER = postgres
    ENCODING = 'UTF8'
    CONNECTION LIMIT = -1;
