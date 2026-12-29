.data
msg: .asciz "primes: "
gap: .asciz " "
.text
li a7, 4
la a0, msg
ecall
li s0, 2
li s1, 0
loop:
li t0, 2
test:
mul t1, t0, t0
bgt t1, s0, prime
rem t2, s0, t0
beqz t2, next
addi t0, t0, 1
j test
prime:
addi s1, s1, 1
li t4, 500
rem t3, s1, t4
bnez t3, next
li a7, 1
mv a0, s0
ecall
li a7, 4
la a0, gap
ecall
next:
addi s0, s0, 1
li t5, 5000
blt s1, t5, loop
li a7, 10
ecall
