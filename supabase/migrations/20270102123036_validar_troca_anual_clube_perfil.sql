-- Mantém a troca de time do coração limitada a uma vez por temporada.
-- A validação acontece no banco para impedir que a regra seja contornada pelo cliente.

alter table public.profiles
  add column if not exists clube_alterado_em timestamptz;

create or replace function public.validar_troca_anual_clube()
returns trigger
language plpgsql
security invoker
set search_path = public, pg_temp
as $$
declare
  temporada_atual integer :=
    extract(year from (now() at time zone 'America/Sao_Paulo'))::integer;
  clube_antigo_esta_na_temporada boolean;
  clube_novo_esta_na_temporada boolean;
begin
  if new.clube is distinct from old.clube then
    select exists (
      select 1
      from public.calendario_brasileirao c
      where c.temporada = temporada_atual
        and (c.mandante = old.clube or c.visitante = old.clube)
    ) into clube_antigo_esta_na_temporada;

    select exists (
      select 1
      from public.calendario_brasileirao c
      where c.temporada = temporada_atual
        and (c.mandante = new.clube or c.visitante = new.clube)
    ) into clube_novo_esta_na_temporada;

    -- O primeiro cadastro do time não consome a troca anual.
    if old.clube is null or btrim(old.clube) = '' then
      if not clube_novo_esta_na_temporada then
        raise exception 'Escolha um dos 20 clubes da temporada atual.';
      end if;
      new.clube_alterado_em := old.clube_alterado_em;
    else
      if clube_antigo_esta_na_temporada then
        raise exception 'Seu time já está entre os 20 clubes da temporada atual. A troca não está disponível.';
      end if;

      if old.clube_alterado_em is not null
         and extract(year from (old.clube_alterado_em at time zone 'America/Sao_Paulo'))::integer = temporada_atual then
        raise exception 'Você já utilizou sua troca de time nesta temporada.';
      end if;

      if not clube_novo_esta_na_temporada then
        raise exception 'O novo time precisa estar entre os 20 clubes da temporada atual.';
      end if;

      new.clube_alterado_em := now();
    end if;
  else
    -- Impede que o cliente apague ou altere manualmente o controle anual.
    new.clube_alterado_em := old.clube_alterado_em;
  end if;

  return new;
end;
$$;

drop trigger if exists trg_validar_troca_anual_clube on public.profiles;

create trigger trg_validar_troca_anual_clube
before update of clube, clube_alterado_em
on public.profiles
for each row
execute function public.validar_troca_anual_clube();
