-- Rift Solo: tells the app where the video is (for Continue Watching) through the file named by RIFT_STATUS,
-- as "<state> <position seconds> <duration seconds>", and makes Esc close the player.
local path = os.getenv("RIFT_STATUS")
local pos, dur = 0, 0

local function write(state)
  if not path then return end
  local f = io.open(path, "w")
  if not f then return end
  f:write(string.format("%s %.1f %.1f\n", state, pos, dur))
  f:close()
end

mp.observe_property("time-pos", "number", function(_, v) if v and v > 0 then pos = v end end)
mp.observe_property("duration", "number", function(_, v) if v and v > 0 then dur = v end end)
mp.add_periodic_timer(2, function() if pos > 0 then write("playing") end end)
mp.register_event("end-file", function(e)
  if e.reason == "eof" then write("eof") elseif e.reason == "error" then write("error") else write("closed") end
end)
mp.add_forced_key_binding("ESC", "rift-close", function() mp.command("quit") end)
