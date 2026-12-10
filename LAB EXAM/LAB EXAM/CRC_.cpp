
#include <iostream>
#include <string>
using namespace std;

string crc(string data, string polynomial) {
    int m = polynomial.length();

    for (int i = 0; i <= (int)data.length() - m; i++) {
        if (data[i] == '1') {
            for (int j = 0; j < m; j++) {
                data[i + j] = (data[i + j] == polynomial[j]) ? '0' : '1';
            }
        }
    }

    return data.substr(data.length() - m + 1);
}

int main() {
    string data, polynomial, received;

    cout << "Enter 7/8-bit ASCII binary data: ";
    cin >> data;

    if ((data.length() != 7 && data.length() != 8) ||
        data.find_first_not_of("01") != string::npos) {
        cout << "Invalid ASCII binary data!";
        return 0;
    }

    cout << "Enter generator polynomial: ";
    cin >> polynomial;

    if (polynomial.length() < 2 ||
        polynomial.front() != '1' ||
        polynomial.back() != '1' ||
        polynomial.find_first_not_of("01") != string::npos) {
        cout << "Invalid generator polynomial!";
        return 0;
    }

    int m = polynomial.length();

    string temp = data + string(m - 1, '0');
    string remainder = crc(temp, polynomial);
    string transmitted = data + remainder;

    cout << "\nCRC Remainder: " << remainder;
    cout << "\nTransmitted Data: " << transmitted;

    cout << "\n\nEnter Received Data: ";
    cin >> received;

    if (received.length() != transmitted.length() ||
        received.find_first_not_of("01") != string::npos) {
        cout << "Invalid received data!";
        return 0;
    }

    string check = crc(received, polynomial);

    if (check.find('1') == string::npos)
        cout << "\nNo Error Detected!";
    else
        cout << "\nError Detected!";

    return 0;
}
