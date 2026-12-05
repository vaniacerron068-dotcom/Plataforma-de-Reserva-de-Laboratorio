-- ATENCIÓN: este script BORRA y vuelve a crear la base de datos.
SET NAMES utf8mb4;
DROP DATABASE IF EXISTS reservas_academicas;
CREATE DATABASE reservas_academicas
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE reservas_academicas;

-- 1. Usuarios del sistema
CREATE TABLE usuario (
    id_usuario BIGINT PRIMARY KEY AUTO_INCREMENT,
    nombres VARCHAR(100) NOT NULL,
    apellidos VARCHAR(100) NOT NULL,
    correo VARCHAR(150) NOT NULL UNIQUE,
    clave VARCHAR(255) NOT NULL,
    rol ENUM('ESTUDIANTE', 'ADMINISTRADOR')
        NOT NULL DEFAULT 'ESTUDIANTE',
    estado ENUM('ACTIVO', 'INACTIVO')
        NOT NULL DEFAULT 'ACTIVO',
    fecha_registro TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 2. Sedes de la institución
CREATE TABLE sede (
    id_sede BIGINT PRIMARY KEY AUTO_INCREMENT,
    nombre VARCHAR(100) NOT NULL UNIQUE,
    direccion VARCHAR(200),
    estado ENUM('ACTIVA', 'INACTIVA')
        NOT NULL DEFAULT 'ACTIVA'
);

-- 3. Laboratorios y espacios académicos
CREATE TABLE espacio (
    id_espacio BIGINT PRIMARY KEY AUTO_INCREMENT,
    id_sede BIGINT NOT NULL,
    nombre VARCHAR(100) NOT NULL,
    tipo ENUM('LABORATORIO', 'AULA', 'OTRO')
        NOT NULL DEFAULT 'LABORATORIO',
    capacidad INT NOT NULL DEFAULT 1,
    descripcion VARCHAR(255),
    equipamiento VARCHAR(500),
    imagen VARCHAR(500),
    estado ENUM('DISPONIBLE', 'MANTENIMIENTO', 'INACTIVO')
        NOT NULL DEFAULT 'DISPONIBLE',

    CONSTRAINT fk_espacio_sede
        FOREIGN KEY (id_sede)
        REFERENCES sede(id_sede),

    CONSTRAINT uq_espacio_sede
        UNIQUE (id_sede, nombre),

    CONSTRAINT chk_espacio_capacidad
        CHECK (capacidad > 0)
);

-- 4. Intervalos horarios disponibles para reservar
CREATE TABLE horario (
    id_horario BIGINT PRIMARY KEY AUTO_INCREMENT,
    hora_inicio TIME NOT NULL,
    hora_fin TIME NOT NULL,
    estado ENUM('ACTIVO', 'INACTIVO')
        NOT NULL DEFAULT 'ACTIVO',

    CONSTRAINT chk_horario_valido
        CHECK (hora_fin > hora_inicio),

    CONSTRAINT uq_horario
        UNIQUE (hora_inicio, hora_fin)
);

-- 5. Reservas realizadas por los usuarios
CREATE TABLE reserva (
    id_reserva BIGINT PRIMARY KEY AUTO_INCREMENT,
    id_usuario BIGINT NOT NULL,
    id_espacio BIGINT NOT NULL,
    id_horario BIGINT NOT NULL,
    fecha DATE NOT NULL,
    motivo VARCHAR(255),
    estado ENUM('PENDIENTE', 'CONFIRMADA', 'CANCELADA')
        NOT NULL DEFAULT 'CONFIRMADA',
    fecha_registro TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_reserva_usuario
        FOREIGN KEY (id_usuario)
        REFERENCES usuario(id_usuario),

    CONSTRAINT fk_reserva_espacio
        FOREIGN KEY (id_espacio)
        REFERENCES espacio(id_espacio),

    CONSTRAINT fk_reserva_horario
        FOREIGN KEY (id_horario)
        REFERENCES horario(id_horario),

    INDEX idx_reserva_espacio_fecha (id_espacio, fecha),
    INDEX idx_reserva_usuario (id_usuario),
    INDEX idx_reserva_horario (id_horario)
);


-- ================ INSERTS INTO  ======================

INSERT INTO sede (nombre, direccion)
VALUES
    ('Sede Principal', 'Dirección de prueba'),
    ('Sede Secundaria', 'Dirección de prueba');

INSERT INTO espacio (
    id_sede, nombre, tipo, capacidad, descripcion,
    equipamiento, imagen, estado
)
VALUES
    (1, 'Laboratorio 101', 'LABORATORIO', 30,
     'Laboratorio de cómputo',
     '30 PCs, Proyector, Pizarra interactiva, Wi-Fi',
     'https://images.unsplash.com/photo-1562774053-701939374585?w=800&auto=format&fit=crop&q=80', 'DISPONIBLE'),
    (1, 'Aula 201', 'AULA', 40,
     'Espacio para clases',
     'Mesas colaborativas, Sistema de sonido, Pantalla táctil',
     'https://images.unsplash.com/photo-1580582932707-520aed937b7b?w=800&auto=format&fit=crop&q=80', 'DISPONIBLE'),
    (2, 'Laboratorio 202', 'LABORATORIO', 25,
     'Laboratorio de práctica de redes',
     'Racks de red, Herramientas de crimpado, Servidores Linux',
     'https://images.unsplash.com/photo-1558494949-ef010cbdcc31?w=800&auto=format&fit=crop&q=80', 'DISPONIBLE'),
    (1, 'Laboratorio 105', 'LABORATORIO', 20,
     'Laboratorio de robótica y sistemas embebidos',
     'Estaciones de soldadura, Osciloscopios, Kits Arduino',
     'https://images.unsplash.com/photo-1581092160607-ee22621dd758?w=800&auto=format&fit=crop&q=80', 'DISPONIBLE'),
    (2, 'Laboratorio 303', 'LABORATORIO', 28,
     'Laboratorio multimedia y diseño',
     'Estaciones de diseño, Tabletas gráficas',
     'https://images.unsplash.com/photo-1531403009284-440f080d1e12?w=800&auto=format&fit=crop&q=80', 'MANTENIMIENTO');

INSERT INTO horario (hora_inicio, hora_fin)
VALUES
    ('08:00:00', '10:00:00'),
    ('10:00:00', '12:00:00'),
    ('12:00:00', '14:00:00'),
    ('14:00:00', '16:00:00'),
    ('16:00:00', '18:00:00'),
    ('18:00:00', '20:00:00');
