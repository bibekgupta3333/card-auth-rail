-- Bootstrap is allowed only when the durable store identity is new and Redis is empty.
if redis.call('EXISTS', unpack(KEYS)) ~= 0 then
    return 0
end
redis.call('XADD', KEYS[2], '*', 'events', '[]')
redis.call('HSET', KEYS[1], 'identity', ARGV[1])
return 1
