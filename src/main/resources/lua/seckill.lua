-- KEYS: stock, reserved users, terminal users, pending journal. ARGV: user ID, order ID.
-- Keep a terminal marker: the SQL unique constraint permits one order per activity,
-- including a cancelled order. The active reservation set is still cleared on close.
if redis.call('SISMEMBER', KEYS[2], ARGV[1]) == 1 or redis.call('SISMEMBER', KEYS[3], ARGV[1]) == 1 then
    return 2
end
local stock = tonumber(redis.call('GET', KEYS[1]) or '0')
if stock <= 0 then return 1 end
redis.call('DECR', KEYS[1])
redis.call('SADD', KEYS[2], ARGV[1])
redis.call('HSET', KEYS[4], ARGV[1], ARGV[2])
return 0
