.data
msg: .asciiz "primes: "
sp: .asciiz " "
.text
li $v0, 4
la $a0, msg
syscall
li $s0, 2
li $s1, 0
loop:
li $t0, 2
test:
mul $t1, $t0, $t0
bgt $t1, $s0, prime
rem $t2, $s0, $t0
beqz $t2, next
addi $t0, $t0, 1
j test
prime:
addi $s1, $s1, 1
rem $t3, $s1, 500
bnez $t3, next
li $v0, 1
move $a0, $s0
syscall
li $v0, 4
la $a0, sp
syscall
next:
addi $s0, $s0, 1
blt $s1, 5000, loop
li $v0, 10
syscall
