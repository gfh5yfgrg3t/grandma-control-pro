-- Run once in Supabase SQL Editor.
-- The function safely updates device presence without relying on HTTP PATCH.
create or replace function public.set_device_online(p_device_id uuid, p_online boolean)
returns void
language plpgsql
security definer
set search_path = public
as $$
begin
  update public.devices
     set online = p_online
   where id = p_device_id
     and owner_id = auth.uid();

  if not found then
    raise exception 'Device not found or access denied';
  end if;
end;
$$;

revoke all on function public.set_device_online(uuid, boolean) from public;
grant execute on function public.set_device_online(uuid, boolean) to authenticated;
