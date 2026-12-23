local id = redis.call("get", KEYS[1])

local threadId = ARGV[1]

if(threadId == id) then
    return redis.call("del", KEYS[1])
end
return 0;
