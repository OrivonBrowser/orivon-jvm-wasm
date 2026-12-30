#include <stdexcept>
#include "two.h"
struct S { std::string s; S() : s("two-static") {} };
static S made;
int two_global = 10;
thread_local int tl = 5;
Shape *two_shape(int s) { return new Square(s); }
void two_throws(int n) { if (n) throw std::invalid_argument("argument " + std::to_string(n)); throw 9; }
int two_calls_back(int x) { return one_from_two_calls_back(x) * 2; }
int two_local() { return tl++; }
std::string two_static() { return made.s; }
