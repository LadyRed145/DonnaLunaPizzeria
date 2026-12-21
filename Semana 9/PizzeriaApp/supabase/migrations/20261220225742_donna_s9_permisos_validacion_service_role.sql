-- Permitir que las escrituras administrativas existentes ejecuten las mismas validaciones.
-- Son funciones puras privadas; no se modifica RLS ni se concede acceso a anon/authenticated.
grant execute on function private.donna_texto_limpio(text,boolean), private.donna_direccion_valida(text) to service_role;
