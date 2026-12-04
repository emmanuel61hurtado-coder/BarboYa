package com.barboya.web;

/**
 * Pantallas de la interfaz. El servidor responde con index.html y React decide
 * que mostrar. Al agregar una ruta en el frontend, agregarla tambien aqui.
 */
public final class SpaRoutes {

    private SpaRoutes() {
    }

    public static final String[] PAGES = {
            "/", "/ingresar", "/registro", "/recuperar", "/seguridad", "/terminos", "/privacidad",
            "/comercios", "/comercios/*", "/pedidos", "/pedidos/*", "/direcciones",
            "/recibidos", "/productos", "/mi-comercio",
            "/verificacion", "/entregas", "/actividad", "/comisiones", "/admin/domiciliarios", "/reportes", "/admin/panel",
            "/soporte", "/soporte/*", "/calificaciones", "/admin/calificaciones",
            "/admin/pedidos", "/admin/soporte", "/admin/soporte/*",
            "/admin/usuarios", "/admin/finanzas", "/admin/auditoria", "/admin/equipo", "/admin/blockchain", "/avisos", "/devoluciones", "/admin/tarifas", "/carrito",
            "/emergencia", "/sos", "/admin/sos", "/reintegros"
    };

    public static final String[] FILES = {"/index.html", "/assets/**", "/favicon.ico", "/sw.js",
            "/manifest.webmanifest", "/icons/**"};
}
