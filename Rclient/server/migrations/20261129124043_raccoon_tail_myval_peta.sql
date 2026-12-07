-- Exclusive "Raccoon Tail" (back slot) for myval_peta only (uuid from Mojang: 205e2ebd-4650-45dd-a224-e030803b7eb4).
-- It is not in the store (the server refuses to sell it) and shows in the wardrobe only for players who own it.
-- Both statements need the player to have played Solar Client once (a row in rclient.players); run again later if not.
insert into rclient.owned_items (uuid, item_id, price)
select p.uuid, 'tail_raccoon', 0
from rclient.players p
where p.uuid = '205e2ebd465045dda224e030803b7eb4'
  and not exists (select 1 from rclient.owned_items o where o.uuid = p.uuid and o.item_id = 'tail_raccoon');

-- equip it for him (only if nothing else is in the back slot)
update rclient.players
set equipped_back = 'tail_raccoon'
where uuid = '205e2ebd465045dda224e030803b7eb4'
  and (equipped_back is null or equipped_back = 'none');
