#include <iostream>
#include <string>
#include <vector>
#include <algorithm>
using namespace std;

// A signal holds two levels per bit (two half-bits): +1, 0 or -1
struct Signal { string name; vector<int> v; int start; };

void add(Signal &s, int first, int second) {
    s.v.push_back(first);
    s.v.push_back(second);
}

Signal unipolarNRZ(const string &d) {
    Signal s{"Unipolar NRZ", {}, 9};
    for (char b : d) { int l = (b == '1') ? 1 : 0; add(s, l, l); }
    return s;
}

Signal polarNRZL(const string &d) {          // 1 = high, 0 = low
    Signal s{"Polar NRZ-L", {}, 9};
    for (char b : d) { int l = (b == '1') ? 1 : -1; add(s, l, l); }
    return s;
}

Signal nrzI(const string &d) {               // 1 = invert, 0 = no change
    Signal s{"NRZ-I", {}, 1};
    int l = 1;
    for (char b : d) { if (b == '1') l = -l; add(s, l, l); }
    return s;
}

Signal bipolarAMI(const string &d) {         // 0 = zero, 1 = alternate +V/-V
    Signal s{"Bipolar AMI", {}, 9};
    int last = -1;
    for (char b : d) {
        if (b == '1') { last = -last; add(s, last, last); }
        else add(s, 0, 0);
    }
    return s;
}

Signal manchester(const string &d) {         // 1 = high->low, 0 = low->high
    Signal s{"Manchester", {}, 9};
    for (char b : d) { int l = (b == '1') ? 1 : -1; add(s, l, -l); }
    return s;
}

Signal diffManchester(const string &d) {     // 0 = transition at start, 1 = none
    Signal s{"Differential Manchester", {}, 9};
    int last = 1;
    for (char b : d) {
        int first = (b == '0') ? -last : last;
        add(s, first, -first);
        last = -first;
    }
    return s;
}

// Draw the waveform on the console
void draw(const Signal &s, const string &d) {
    const int W = 4;                          // width of one half-bit
    int n = s.v.size();
    vector<string> g(3, string(n * W + 1, ' '));
    for (int i = 0; i <= n; i += 2)
        for (int r = 0; r < 3; r++) g[r][i * W] = ':';

    int prev = (s.start == 9) ? s.v[0] : s.start;
    for (int i = 0; i < n; i++) {
        int r = 1 - s.v[i], p = 1 - prev, x = i * W;
        for (int c = 1; c < W; c++) g[r][x + c] = '_';
        if (r != p)
            for (int k = min(r, p) + 1; k <= max(r, p); k++) g[k][x] = '|';
        else if (i % 2 == 1) g[r][x] = '_';
        prev = s.v[i];
    }

    cout << "\n" << s.name << "\n     ";
    for (char b : d) cout << "   " << b << "    ";
    cout << "\n";
    const char *label[3] = {" +V  ", "  0  ", " -V  "};
    for (int r = 0; r < 3; r++) cout << label[r] << g[r] << "\n";
}

int main() {
    string d;
    cout << "Enter binary data (e.g. 101000110): ";
    cin >> d;
    if (d.empty() || d.find_first_not_of("01") != string::npos) {
        cout << "Invalid input! Use only 0 and 1.\n";
        return 1;
    }

    vector<Signal> all = {unipolarNRZ(d), polarNRZL(d), nrzI(d),
                          bipolarAMI(d), manchester(d), diffManchester(d)};
    for (const Signal &s : all) draw(s, d);
    return 0;
}