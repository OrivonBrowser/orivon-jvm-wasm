def fib(n) = n < 2 ? n : fib(n-1) + fib(n-2)
puts fib(24)
h = Hash.new(0); "the quick brown fox jumps over the lazy dog ".*(200).split.each { |w| h[w] += 1 }
puts h.sort_by { |k, v| [-v, k] }.first(4).inspect
puts (1..30).inject(:*)
S = Struct.new(:a, :b); puts S.new(1, [2, 3]).inspect
e = Enumerator.new { |y| x = 0; loop { y << x; x += 3 } }
puts e.lazy.select(&:even?).first(5).inspect
f = Fiber.new { |x| loop { x = Fiber.yield(x * 2) } }
puts 5.times.map { |i| f.resume(i) }.inspect
ts = (1..4).map { |i| Thread.new(i) { |n| n * 500500 } }
puts ts.map(&:value).sum
require 'stringio'; require 'set'; require 'json'
puts JSON.generate({'a' => [1, 2.5, nil, true], 's' => Set[1, 2].to_a})
printf("%.6f %08x %s\n", Math::PI, 255, "abc".each_char.map(&:ord).pack("C*"))
begin; raise ArgumentError, "bad"; rescue => ex; puts "#{ex.class}: #{ex.message}"; end
puts "abc123def".scan(/\d/).join(",")
