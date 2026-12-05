package api;

/** Error que se devuelve al cliente con un código HTTP concreto. */
class ApiException extends RuntimeException {

    final int estado;

    ApiException(int estado, String mensaje) {
        super(mensaje);
        this.estado = estado;
    }
}
