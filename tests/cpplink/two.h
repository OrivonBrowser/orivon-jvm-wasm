#include <string>
struct Shape { virtual std::string name() = 0; virtual int area() = 0; virtual ~Shape() {} };
struct Square : Shape { int side; Square(int s) : side(s) {} std::string name() override { return "sq"; } int area() override { return side * side; } };
Shape *two_shape(int);
void two_throws(int);
int two_calls_back(int);
int two_local();
std::string two_static();
extern int two_global;
/* In the first library, which the second needs as much as the first needs it. */
extern "C" int one_from_two_calls_back(int);
