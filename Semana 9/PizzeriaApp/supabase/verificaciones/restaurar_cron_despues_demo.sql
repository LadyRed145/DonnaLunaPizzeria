-- Ejecutar en el SQL Editor de DONNA LUNA al concluir la demostración.
-- Restaura frecuencia anterior; no modifica ni elimina avisos o pedidos.
do $$
declare j bigint;
begin
  select jobid into strict j from cron.job
  where jobname='donna_s9_avisos_programados'
    and command='select private.generar_avisos_donna(now());'
    and active and schedule in ('*/5 * * * *','* * * * *');
  perform cron.alter_job(j,schedule:='*/5 * * * *');
end $$;
select jobname,schedule,active from cron.job where jobname='donna_s9_avisos_programados';
