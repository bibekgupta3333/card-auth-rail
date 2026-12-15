-- KEYS share a cluster slot. ARGV are account field, old snapshot, new snapshot,
-- optional index field, expected index owner, index owner, audit events and store identity.
local function has_type(key, expected)
    local actual = redis.call('TYPE', key).ok
    return actual == 'none' or actual == expected
end

if not has_type(KEYS[1], 'hash') or not has_type(KEYS[2], 'stream') then
    return redis.error_reply('CardGuard state keys have an unexpected type')
end

if redis.call('HGET', KEYS[1], 'identity') ~= ARGV[8] or redis.call('EXISTS', KEYS[2]) ~= 1 then
    return -1
end

local before = redis.call('HGET', KEYS[1], ARGV[1]) or ''
if before ~= ARGV[2] then
    return 0
end
if ARGV[4] ~= '' then
    local owner = redis.call('HGET', KEYS[1], ARGV[4]) or ''
    if owner ~= ARGV[5] then
        return 0
    end
end

local change = {ARGV[1], ARGV[3]}
if ARGV[4] ~= '' then
    change[3] = ARGV[4]
    change[4] = ARGV[6]
end

-- A single stream entry holds all audit records for this transaction.
if ARGV[7] ~= '[]' then
    redis.call('XADD', KEYS[2], '*', 'events', ARGV[7])
end
redis.call('HSET', KEYS[1], unpack(change))
return 1
