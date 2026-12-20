-- Pelo memory schema (run once in Supabase → SQL Editor).

create table if not exists public.pelo_memory (
  id uuid primary key default gen_random_uuid(),
  user_id text not null default 'default',
  content text not null,
  created_at timestamptz not null default now()
);
create index if not exists pelo_memory_user_idx on public.pelo_memory (user_id, created_at desc);

create table if not exists public.pelo_messages (
  id uuid primary key default gen_random_uuid(),
  user_id text not null default 'default',
  conversation_id text not null default 'default',
  role text not null check (role in ('user', 'assistant')),
  content text not null,
  created_at timestamptz not null default now()
);
create index if not exists pelo_messages_conv_idx on public.pelo_messages (conversation_id, created_at asc);

-- The brain uses the service role key (server-side only), so keep RLS on with no public policies.
alter table public.pelo_memory enable row level security;
alter table public.pelo_messages enable row level security;
