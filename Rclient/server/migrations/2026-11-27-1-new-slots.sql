-- 1.0.22: wings/backpacks, face items and pets per player
alter table rclient.players add column if not exists equipped_back text;
alter table rclient.players add column if not exists equipped_face text;
alter table rclient.players add column if not exists equipped_pet text;
