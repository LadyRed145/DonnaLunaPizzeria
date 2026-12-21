-- Configuración temporal autorizada para el video EFT, aplicada a Donna Luna.
-- No es una migración de esquema. No se necesita volver a ejecutar al instalar el APK.
do $$
declare j bigint;
begin
  select jobid into strict j from cron.job
  where jobname='donna_s9_avisos_programados'
    and command='select private.generar_avisos_donna(now());'
    and active and schedule in ('*/5 * * * *','* * * * *');
  perform cron.alter_job(j,schedule:='* * * * *');
end $$;
select jobname,schedule,active from cron.job where jobname='donna_s9_avisos_programados';
